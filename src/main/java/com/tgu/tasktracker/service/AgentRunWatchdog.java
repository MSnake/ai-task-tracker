package com.tgu.tasktracker.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;
import com.tgu.tasktracker.service.workflow.WorkflowService;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Наблюдатель за запусками агентов; работает на каждом экземпляре backend и общается с другими только через БД.
 * <ol>
 *     <li>Сверяет локальные процессы со строками {@code agent_run}: нет строки, запуск неактивен или запрошена
 *     остановка — процесс завершается.</li>
 *     <li>Запуск этого экземпляра с запросом остановки, но без процесса (сервер перезапускали) закрывается как
 *     {@code STOPPED}.</li>
 *     <li>Активный запуск любого экземпляра, чей лог на общем диске не менялся дольше {@code idle-timeout},
 *     закрывается как {@code STOPPED}.</li>
 * </ol>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentRunWatchdog {

    private static final String ORPHAN_MESSAGE = "Процесс агента недоступен после перезапуска сервера";

    private final AgentRunEntityService runService;
    private final AgentProcessRegistry registry;
    private final AppProperties properties;
    private final WorkflowService workflowService;

    @Scheduled(fixedDelayString = "${app.agent.watchdog-interval:PT10S}")
    public void tick() {
        check(Instant.now()).subscribe(ignored -> { },
                e -> log.error("Ошибка наблюдателя за запусками агентов", e));
    }

    /**
     * Один цикл проверки на момент {@code now}; ошибка шага логируется и не прерывает остальные.
     */
    public Mono<Void> check(Instant now) {
        return step("сверка локальных процессов", reconcileLocal())
                .then(step("проверка активных запусков", checkActive(now)));
    }

    private Mono<Void> step(String name, Mono<Void> action) {
        return action.onErrorResume(e -> {
            log.error("Ошибка наблюдателя, шаг «{}»: {}", name, e.getMessage(), e);
            return Mono.empty();
        });
    }

    private Mono<Void> reconcileLocal() {
        return Mono.defer(() -> {
            Set<UUID> ids = registry.ids();
            if (ids.isEmpty()) {
                return Mono.empty();
            }
            return runService.findAllByIds(ids).collectMap(AgentRunEntity::getId)
                    .flatMap(rows -> Flux.fromIterable(ids).concatMap(id -> reconcile(id, rows.get(id))).then());
        });
    }

    private Mono<Void> reconcile(UUID id, AgentRunEntity row) {
        boolean active = Objects.nonNull(row) && Boolean.TRUE.equals(row.getActive());
        boolean stopRequested = Objects.nonNull(row) && Boolean.TRUE.equals(row.getStopRequested());
        if (active && !stopRequested) {
            return Mono.empty();
        }
        Mono<Void> close = active
                ? runService.finishIfActive(id, AgentRunStatus.STOPPED, null, null).then()
                : Mono.empty();
        return close.then(destroy(id));
    }

    private Mono<Void> checkActive(Instant now) {
        return runService.findActive()
                .concatMap(run -> checkRun(run, now).onErrorResume(e -> {
                    log.error("Ошибка проверки запуска агента {}: {}", run.getId(), e.getMessage(), e);
                    return Mono.empty();
                }))
                .then();
    }

    private Mono<Void> checkRun(AgentRunEntity run, Instant now) {
        UUID id = run.getId();
        boolean own = Objects.equals(run.getInstanceId(), properties.getInstanceId());
        if (own && Boolean.TRUE.equals(run.getStopRequested()) && registry.find(id).isEmpty()) {
            return runService.finishIfActive(id, AgentRunStatus.STOPPED, null, ORPHAN_MESSAGE).then();
        }
        Duration idleTimeout = workflowService.currentLenient().idleTimeout();
        return lastActivity(run)
                .filter(last -> Duration.between(last, now).compareTo(idleTimeout) > 0)
                .flatMap(last -> runService.finishIfActive(id, AgentRunStatus.STOPPED, null,
                        "Нет активности в логе дольше " + idleTimeout))
                .filter(Boolean::booleanValue)
                .flatMap(updated -> registry.find(id).isPresent() ? destroy(id) : Mono.<Void>empty());
    }

    /**
     * Время последней активности: изменение файла лога, а если файла нет — время запуска.
     */
    private Mono<Instant> lastActivity(AgentRunEntity run) {
        return Mono.fromCallable(() -> {
            Path log = Path.of(run.getLogFile());
            try {
                return Files.exists(log) ? Files.getLastModifiedTime(log).toInstant() : run.getStartedAt();
            } catch (IOException e) {
                return run.getStartedAt();
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    private Mono<Void> destroy(UUID id) {
        return Mono.fromCallable(() -> registry.destroy(id)).subscribeOn(Schedulers.boundedElastic()).then();
    }
}
