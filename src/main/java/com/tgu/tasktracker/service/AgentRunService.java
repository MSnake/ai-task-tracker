package com.tgu.tasktracker.service;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;
import com.tgu.tasktracker.service.entity.TaskEntityService;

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

    /**
     * Запуски по необязательным фильтрам, новые сверху, с названиями задач.
     */
    public Flux<AgentRunView> list(UUID taskId, AgentRunStatus status, Boolean active) {
        return Mono.zip(titles(), runService.search(taskId, status, active).collectList())
                .flatMapMany(tuple -> Flux.fromIterable(tuple.getT2().stream()
                        .map(run -> new AgentRunView(run, title(tuple.getT1(), run))).toList()));
    }

    public Mono<AgentRunView> get(UUID id) {
        return Mono.zip(titles(), runService.getById(id))
                .map(tuple -> new AgentRunView(tuple.getT2(), title(tuple.getT1(), tuple.getT2())));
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

    private Mono<Void> doStop(AgentRunEntity run) {
        UUID id = run.getId();
        if (registry.find(id).isPresent()) {
            return runService.finishIfActive(id, AgentRunStatus.STOPPED, null, null)
                    .then(Mono.fromCallable(() -> registry.destroy(id)).subscribeOn(Schedulers.boundedElastic()))
                    .then();
        }
        if (Objects.equals(run.getInstanceId(), properties.getInstanceId())) {
            return runService.finishIfActive(id, AgentRunStatus.STOPPED, null, ORPHAN_MESSAGE).then();
        }
        return runService.requestStop(id).then();
    }

    private Mono<Map<UUID, String>> titles() {
        return taskService.findAllLight(null).collectMap(TaskEntity::getId, TaskEntity::getTitle, HashMap::new);
    }

    private static String title(Map<UUID, String> titles, AgentRunEntity run) {
        return Objects.isNull(run.getTaskId()) ? null : titles.get(run.getTaskId());
    }
}
