package com.tgu.tasktracker.service;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunKind;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;
import com.tgu.tasktracker.service.entity.TaskEntityService;
import com.tgu.tasktracker.service.workflow.WorkflowService;
import com.tgu.tasktracker.utils.TaskKeyUtils;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Составные операции над запусками агентов: список с названиями задач и остановка.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentRunService {

    private static final String ORPHAN_MESSAGE = "Процесс агента недоступен после перезапуска сервера";

    private final AgentRunEntityService runService;
    private final AgentProcessRegistry registry;
    private final TaskEntityService taskService;
    private final AppProperties properties;
    private final WorkflowService workflowService;

    /**
     * Запуски по необязательным фильтрам, новые сверху, с названиями задач.
     */
    public Flux<AgentRunView> list(UUID taskId, AgentRunStatus status, Boolean active) {
        return Mono.zip(titles(), runService.search(taskId, status, active).collectList())
                .flatMapMany(tuple -> {
                    int maxAttempts = maxAttempts();
                    return Flux.fromIterable(tuple.getT2().stream()
                            .map(run -> view(tuple.getT1(), run, maxAttempts)).toList());
                });
    }

    public Mono<AgentRunView> get(UUID id) {
        return Mono.zip(titles(), runService.getById(id))
                .map(tuple -> view(tuple.getT1(), tuple.getT2(), maxAttempts()));
    }

    /**
     * Останавливает активный запуск. Локальный процесс завершается сразу (сначала запись {@code STOPPED} в БД,
     * затем завершение процесса, чтобы итог не перезаписался кодом выхода); запуск другого экземпляра получает
     * {@code stop_requested} — процесс завершит его владелец; запуск этого экземпляра без процесса (после
     * перезапуска сервера) помечается {@code STOPPED} без завершения процесса ОС.
     */
    public Mono<AgentRunView> stop(UUID id) {
        return runService.getById(id)
                .flatMap(run -> {
                    if (!Boolean.TRUE.equals(run.getActive())) {
                        return Mono.error(new ImpossibleOperationException("Agent run is not active: " + id,
                                "Агент уже не работает"));
                    }
                    return doStop(run).then(get(id));
                })
                .doOnSuccess(view -> log.info("Остановка запуска агента: runId {}, статус {}, stopRequested {}", id,
                        view.run().getStatus(), view.run().getStopRequested()))
                .doOnError(e -> log.warn("Не удалось остановить запуск агента {}: {}", id, e.getMessage()));
    }

    /**
     * Аварийная остановка: останавливает все активные запуски (способ — как в {@link #stop}), кроме тех, остановка которых
     * уже запрошена. Сбой одного запуска логируется и не прерывает остальные.
     *
     * @return число запусков, остановленных или поставленных на остановку
     */
    public Mono<Integer> stopAll() {
        return runService.findActive()
                .filter(run -> !Boolean.TRUE.equals(run.getStopRequested()))
                .concatMap(run -> doStop(run).thenReturn(1).onErrorResume(e -> {
                    log.error("Не удалось остановить запуск агента {}: {}", run.getId(), e.getMessage());
                    return Mono.just(0);
                }))
                .reduce(0, Integer::sum)
                .doOnSuccess(count -> log.info("Аварийная остановка агентов: остановлено запусков {}", count));
    }

    /**
     * Reconcile: останавливает активные запуски задач, которые перевели в {@code DONE} или перевели на ручное исполнение. Запуски без
     * задачи, с несуществующей задачей и с уже запрошенной остановкой пропускаются; статус вне активных (например,
     * {@code CHECKING}) причиной не считается. Причина пишется в {@code error} для запуска этого экземпляра; запуск другого
     * экземпляра получает только запрос остановки, и причина в нём не сохраняется. Сбой одного запуска логируется и не
     * прерывает остальные.
     *
     * @return число остановленных или поставленных на остановку запусков
     */
    public Mono<Integer> reconcile() {
        return Mono.zip(titles(), runService.findActive().collectList()).flatMap(tuple -> {
            Map<UUID, TaskEntity> tasks = tuple.getT1();
            return Flux.fromIterable(tuple.getT2())
                    .filter(run -> !Boolean.TRUE.equals(run.getStopRequested()))
                    .concatMap(run -> {
                        String reason = reconcileReason(run, tasks);
                        if (Objects.isNull(reason)) {
                            return Mono.just(0);
                        }
                        return doStop(run, reason)
                                .doOnSuccess(done -> log.info("Reconcile: остановлен запуск {}, задача {}: {}",
                                        run.getId(), run.getTaskId(), reason))
                                .thenReturn(1)
                                .onErrorResume(e -> {
                                    log.error("Reconcile: не удалось остановить запуск {}: {}", run.getId(), e.getMessage());
                                    return Mono.just(0);
                                });
                    })
                    .reduce(0, Integer::sum);
        });
    }

    private static String reconcileReason(AgentRunEntity run, Map<UUID, TaskEntity> tasks) {
        TaskEntity task = Objects.isNull(run.getTaskId()) ? null : tasks.get(run.getTaskId());
        if (Objects.isNull(task)) {
            return null;
        }
        if (task.getStatus() == TaskStatus.DONE) {
            return "задача переведена в DONE";
        }
        if (Boolean.FALSE.equals(task.getAiExecution())) {
            return "у задачи включено ручное исполнение";
        }
        if (run.getKind() == AgentRunKind.REVIEW) {
            if (task.getStatus() != TaskStatus.CHECKING) {
                return "задача выведена из Checking";
            }
            return Boolean.TRUE.equals(task.getAiCheck()) ? null : "у задачи снята галочка AI-Review";
        }
        return null;
    }

    private Mono<Void> doStop(AgentRunEntity run) {
        return doStop(run, null);
    }

    private Mono<Void> doStop(AgentRunEntity run, String reason) {
        UUID id = run.getId();
        if (registry.find(id).isPresent()) {
            return runService.finishIfActive(id, AgentRunStatus.STOPPED, null, reason)
                    .then(Mono.fromCallable(() -> registry.destroy(id)).subscribeOn(Schedulers.boundedElastic()))
                    .then();
        }
        if (Objects.equals(run.getInstanceId(), properties.getInstanceId())) {
            return runService.finishIfActive(id, AgentRunStatus.STOPPED, null,
                    Objects.nonNull(reason) ? reason : ORPHAN_MESSAGE).then();
        }
        return runService.requestStop(id).then();
    }

    private Mono<Map<UUID, TaskEntity>> titles() {
        return taskService.findAllLight(null).collectMap(TaskEntity::getId, task -> task, HashMap::new);
    }

    /** Лимит попыток из WORKFLOW.md; без рабочей версии файла — из {@code app.agent.retry}. */
    private int maxAttempts() {
        try {
            return workflowService.current().retry().maxAttempts();
        } catch (ImpossibleOperationException e) {
            return properties.getAgent().getRetry().getMaxAttempts();
        }
    }

    private static AgentRunView view(Map<UUID, TaskEntity> tasks, AgentRunEntity run, int maxAttempts) {
        TaskEntity task = Objects.isNull(run.getTaskId()) ? null : tasks.get(run.getTaskId());
        if (Objects.isNull(task)) {
            return new AgentRunView(run, null, null, maxAttempts);
        }
        String key = Objects.isNull(task.getWorkspaceCode()) || Objects.isNull(task.getNumber())
                ? null : TaskKeyUtils.format(task.getWorkspaceCode(), task.getNumber());
        return new AgentRunView(run, task.getTitle(), key, maxAttempts);
    }
}
