package com.tgu.tasktracker.service.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.dao.repository.TaskR2dbcRepository;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.utils.ParseUtils;
import com.tgu.tasktracker.utils.TaskKeyUtils;
import com.tgu.tasktracker.utils.ContextUtil;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.transaction.annotation.Transactional;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * CRUD-сервис задач.
 */
@Slf4j
@Service
public class TaskEntityService extends BaseEntityService<TaskEntity, UUID> {

    private final TaskR2dbcRepository repository;

    public TaskEntityService(TaskR2dbcRepository repository) {
        super(repository);
        this.repository = repository;
    }

    /**
     * Задачи без бинарных данных иконки; при непустом {@code status} — только с этим статусом.
     */
    public Flux<TaskEntity> findAllLight(TaskStatus status) {
        return Objects.isNull(status) ? repository.findAllLight() : repository.findAllLightByStatus(status.name());
    }

    /**
     * Полная задача (с данными иконки) или {@link NotFoundException}.
     */
    public Mono<TaskEntity> getById(UUID id) {
        return repository.findFullById(id).switchIfEmpty(Mono.error(notFound(id)));
    }

    /**
     * Задача без бинарных данных иконки или {@link NotFoundException}.
     */
    public Mono<TaskEntity> getLightById(UUID id) {
        return repository.findLightById(id).switchIfEmpty(Mono.error(notFound(id)));
    }

    /**
     * Идентификатор задачи по UUID или по ключу {@code TEAM-1} (регистр кода не важен). UUID возвращается без обращения
     * к БД; неверный формат — {@link ValidationException}, неизвестный ключ — {@link NotFoundException}.
     */
    public Mono<UUID> resolveId(String idOrKey) {
        return Mono.defer(() -> {
            if (!StringUtils.hasText(idOrKey)) {
                return Mono.<UUID>error(new ValidationException("Task id or key is required", "Не указан идентификатор или ключ задачи"));
            }
            String value = idOrKey.trim();
            if (ParseUtils.isUuid(value)) {
                return Mono.just(UUID.fromString(value));
            }
            TaskKeyUtils.ParsedKey key = TaskKeyUtils.parse(value);
            return repository.findIdByKey(key.code(), key.number()).switchIfEmpty(Mono.error(
                    new NotFoundException("Task not found: " + value, "Задача не найдена: " + value)));
        });
    }

    /**
     * Обновляет время последнего изменения задачи; если задачи нет — {@link NotFoundException}.
     */
    @Transactional
    public Mono<Void> touch(UUID id) {
        return Mono.deferContextual(ctx -> repository.touch(id, Instant.now().toEpochMilli(), ContextUtil.getUser(ctx)))
                .flatMap(updated -> updated > 0 ? Mono.<Void>empty() : Mono.error(notFound(id)));
    }

    /**
     * Удаляет задачу; вопросы удаляются каскадно на уровне БД.
     */
    @Transactional
    public Mono<Void> deleteById(UUID id) {
        return repository.deleteById(id);
    }

    private NotFoundException notFound(UUID id) {
        return new NotFoundException("Task not found: " + id, "Задача не найдена");
    }
}
