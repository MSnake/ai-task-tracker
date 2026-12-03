package com.tgu.tasktracker.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;
import com.tgu.tasktracker.service.entity.AgentRunEntityService.LastRun;
import com.tgu.tasktracker.service.entity.TaskCommentEntityService;
import com.tgu.tasktracker.service.workflow.WorkflowConfig;
import com.tgu.tasktracker.service.workflow.WorkflowService;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

/**
 * Диспетчер: по таймеру берёт готовые задачи и запускает агентов, пока есть свободные слоты {@code max-concurrent}.
 * Выключен по умолчанию ({@code app.agent.dispatcher.enabled}). Тик выполняет один экземпляр за интервал (ShedLock);
 * от двойного запуска одной задачи защищает ещё и частичный уникальный индекс {@code agent_run}. Задача снова
 * становится кандидатом, только если её изменили после завершения последнего запуска.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentDispatcher {

    /** Сколько агентов стартует одновременно (хуки создания каталога могут быть долгими). */
    private static final int LAUNCH_PARALLELISM = 4;

    private final AppProperties properties;
    private final WorkflowService workflowService;
    private final TaskBoardService boardService;
    private final AgentRunEntityService runService;
    private final AgentLaunchService launchService;
    private final AgentRunService agentRunService;
    private final TaskCommentEntityService commentService;

    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicReference<Instant> lastTickAt = new AtomicReference<>();

    /**
     * Состояние диспетчера на этом экземпляре.
     *
     * @param enabled    включён ли автозапуск
     * @param interval   пауза между опросами
     * @param lastTickAt время последнего тика на этом экземпляре; пусто, если тиков ещё не было
     */
    public record Status(boolean enabled, Duration interval, Instant lastTickAt) {
    }

    /**
     * Плановый тик. Блокировка держится не меньше интервала, потому что цепочка выполняется асинхронно и метод
     * возвращается сразу; пока предыдущий тик этого экземпляра не завершён, новый пропускается.
     */
    @Scheduled(fixedDelayString = "${app.agent.dispatcher.interval:PT30S}")
    @SchedulerLock(name = "agentDispatcher", lockAtMostFor = "PT5M",
            lockAtLeastFor = "${app.agent.dispatcher.interval:PT30S}")
    public void tick() {
        lastTickAt.set(Instant.now());
        if (!running.compareAndSet(false, true)) {
            log.debug("Диспетчер: предыдущий тик ещё выполняется, пропуск");
            return;
        }
        dispatch()
                .doFinally(signal -> running.set(false))
                .subscribe(started -> { },
                        e -> log.error("Ошибка диспетчера агентов: {}", e.getMessage(), e));
    }

    /**
     * Один цикл: выбирает кандидатов и запускает агентов на свободные слоты.
     *
     * @return число запущенных агентов
     */
    public Mono<Integer> dispatch() {
        return Mono.deferContextual(Mono::just).flatMap(ctx -> {
            if (!properties.getAgent().getDispatcher().isEnabled()) {
                return Mono.just(0);
            }
            WorkflowConfig workflow;
            try {
                workflow = workflowService.current();
            } catch (ImpossibleOperationException e) {
                log.warn("Диспетчер: тик пропущен, WORKFLOW.md недоступен: {}", e.getMessage());
                return Mono.just(0);
            }
            return agentRunService.reconcile()
                    .onErrorResume(e -> {
                        log.warn("Диспетчер: reconcile запусков не выполнен: {}", e.getMessage());
                        return Mono.just(0);
                    })
                    .then(Mono.defer(() -> Mono.zip(runService.findActive().collectList(),
                            runService.lastRunByTask(), commentService.countRejectedSinceHuman())))
                    .flatMap(tuple -> launch(workflow, tuple.getT1(), tuple.getT2(), tuple.getT3()));
        });
    }

    /**
     * Состояние диспетчера: флаг, интервал и время последнего тика на этом экземпляре.
     */
    public Status status() {
        AppProperties.Dispatcher dispatcher = properties.getAgent().getDispatcher();
        return new Status(dispatcher.isEnabled(), dispatcher.getInterval(), lastTickAt.get());
    }

    private Mono<Integer> launch(WorkflowConfig workflow, List<AgentRunEntity> active,
                                 Map<UUID, LastRun> lastRuns, Map<UUID, Long> rejectedRounds) {
        int free = Math.max(0, workflow.maxConcurrent() - active.size());
        if (free == 0) {
            log.debug("Диспетчер: свободных слотов нет (активных запусков {})", active.size());
            return Mono.just(0);
        }
        Set<UUID> busy = active.stream().map(AgentRunEntity::getTaskId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return boardService.listDispatchCandidates(workflow.activeStatuses(), lastRuns, rejectedRounds,
                        workflow.reviewMaxRounds(), workflow.retry(), Instant.now())
                .filter(candidate -> !busy.contains(candidate.task().getId()))
                .take(free)
                .flatMap(candidate -> launchService.runForTask(candidate.task().getId(), candidate.attempt())
                        .doOnSuccess(run -> {
                            if (candidate.attempt() > 1) {
                                log.info("Диспетчер: повтор запуска, задача {}, попытка {} из {}", candidate.task().getId(),
                                        candidate.attempt(), workflow.retry().maxAttempts());
                            }
                        })
                        .map(run -> 1)
                        .onErrorResume(e -> {
                            log.warn("Диспетчер: не удалось запустить агента для задачи {}: {}", candidate.task().getId(),
                                    e.getMessage());
                            return Mono.just(0);
                        }), LAUNCH_PARALLELISM)
                .reduce(0, Integer::sum)
                .doOnSuccess(started -> {
                    if (started > 0) {
                        log.info("Диспетчер: свободных слотов {}, запущено агентов {}", free, started);
                    } else {
                        log.debug("Диспетчер: свободных слотов {}, подходящих задач нет", free);
                    }
                });
    }
}
