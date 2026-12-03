package com.tgu.tasktracker.service.entity;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.projection.TaskLastRun;
import com.tgu.tasktracker.dao.model.type.AgentRunKind;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.dao.repository.AgentRunR2dbcRepository;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.NotFoundException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * CRUD-сервис запусков агентов и условные переходы состояния запуска.
 */
@Slf4j
@Service
public class AgentRunEntityService extends BaseEntityService<AgentRunEntity, UUID> {

    private final AgentRunR2dbcRepository repository;

    public AgentRunEntityService(AgentRunR2dbcRepository repository) {
        super(repository);
        this.repository = repository;
    }

    /**
     * Регистрирует новый активный запуск; если для той же цели уже есть активный — {@link ImpossibleOperationException}.
     */
    @Transactional
    public Mono<AgentRunEntity> register(AgentRunEntity run) {
        return repository.save(run)
                .onErrorMap(DataIntegrityViolationException.class, e -> new ImpossibleOperationException(
                        "Agent is already running for task " + run.getTaskId(), "Агент уже запущен и ещё работает"))
                .doOnSuccess(saved -> log.info("Зарегистрирован запуск агента: runId {}, задача {}, агент {}",
                        saved.getId(), saved.getTaskId(), saved.getAgentId()));
    }

    /**
     * Запуск по идентификатору или {@link NotFoundException}.
     */
    public Mono<AgentRunEntity> getById(UUID id) {
        return repository.findById(id).switchIfEmpty(Mono.error(
                new NotFoundException("Agent run not found: " + id, "Запуск агента не найден")));
    }

    /**
     * Запуски по необязательным фильтрам, новые сверху.
     */
    public Flux<AgentRunEntity> search(UUID taskId, AgentRunStatus status, Boolean active) {
        return repository.search(taskId, status == null ? null : status.name(), active);
    }

    /**
     * Активный запуск проверки (AI-Reviewer) задачи; пусто, если проверка не идёт.
     */
    public Mono<AgentRunEntity> findActiveReview(UUID taskId) {
        return repository.search(taskId, null, true).filter(run -> run.getKind() == AgentRunKind.REVIEW).next();
    }

    /**
     * Записывает вердикт проверки в запуск: {@code true} — замечаний нет, {@code false} — есть замечания.
     */
    @Transactional
    public Mono<Void> setReviewApproved(UUID runId, boolean approved) {
        return repository.updateReviewApproved(runId, approved).then();
    }

    public Flux<AgentRunEntity> findActive() {
        return repository.findByActiveTrue();
    }

    /**
     * Последний завершённый запуск задачи: момент завершения, статус и номер попытки.
     *
     * @param finishedAt момент завершения
     * @param status     статус запуска
     * @param attempt    номер попытки подряд
     * @param kind       тип запуска
     */
    public record LastRun(Instant finishedAt, AgentRunStatus status, int attempt, AgentRunKind kind) {
    }

    /**
     * Последний завершённый запуск по каждой задаче; у задач без завершённых запусков записи нет.
     */
    public Mono<Map<UUID, LastRun>> lastRunByTask() {
        return repository.findLastRunByTask()
                .collectMap(TaskLastRun::taskId, run -> new LastRun(Instant.ofEpochMilli(run.finishedAt()),
                        AgentRunStatus.valueOf(run.status()), Objects.isNull(run.attempt()) ? 1 : run.attempt(),
                        Objects.isNull(run.kind()) ? AgentRunKind.WORK : AgentRunKind.valueOf(run.kind())));
    }

    public Flux<AgentRunEntity> findAllByIds(Collection<UUID> ids) {
        return repository.findAllById(ids);
    }

    /**
     * Переводит активный запуск в конечное состояние; {@code true}, если запуск был активен и обновлён.
     */
    @Transactional
    public Mono<Boolean> finishIfActive(UUID id, AgentRunStatus status, Integer exitCode, String error) {
        return repository.finishIfActive(id, status.name(), exitCode, Instant.now().toEpochMilli(), error)
                .map(updated -> updated > 0)
                .doOnSuccess(updated -> log.info("Завершение запуска агента: runId {}, статус {}, обновлено {}",
                        id, status, updated));
    }

    /**
     * Помечает активный запуск как «остановка запрошена»; {@code true}, если запуск был активен.
     */
    @Transactional
    public Mono<Boolean> requestStop(UUID id) {
        return repository.requestStop(id).map(updated -> updated > 0)
                .doOnSuccess(updated -> log.info("Запрошена остановка запуска агента: runId {}, обновлено {}", id, updated));
    }

    @Transactional
    public Mono<Void> updatePid(UUID id, Long pid) {
        return repository.updatePid(id, pid).then();
    }
}
