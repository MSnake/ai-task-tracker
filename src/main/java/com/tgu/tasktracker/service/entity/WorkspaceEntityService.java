package com.tgu.tasktracker.service.entity;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.WorkspaceEntity;
import com.tgu.tasktracker.dao.repository.WorkspaceR2dbcRepository;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.utils.validator.WorkspaceValidator;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * CRUD-сервис рабочих областей: создание, изменение, удаление, область по умолчанию и выдача номеров задач.
 */
@Slf4j
@Service
public class WorkspaceEntityService extends BaseEntityService<WorkspaceEntity, UUID> {

    private final WorkspaceR2dbcRepository repository;
    private final WorkspaceValidator validator;

    public WorkspaceEntityService(WorkspaceR2dbcRepository repository, WorkspaceValidator validator) {
        super(repository);
        this.repository = repository;
        this.validator = validator;
    }

    /**
     * Область с числом задач или {@link NotFoundException}.
     */
    public Mono<WorkspaceEntity> getById(UUID id) {
        return repository.findWithTaskCountById(id)
                .switchIfEmpty(Mono.error(new NotFoundException("Workspace not found: " + id, "Рабочая область не найдена")));
    }

    /**
     * Область по коду (регистр не важен) или {@link NotFoundException}.
     */
    public Mono<WorkspaceEntity> getByCode(String code) {
        String normalized = normalizeCode(code);
        return repository.findByCode(normalized).switchIfEmpty(Mono.error(
                new NotFoundException("Workspace not found: " + normalized, "Рабочая область не найдена: " + normalized)));
    }

    /**
     * Все области с числом задач.
     */
    public Flux<WorkspaceEntity> findAllWithTaskCount() {
        return repository.findAllWithTaskCount();
    }

    /**
     * Создаёт область: код приводится к верхнему регистру, счётчик номеров — 1, областью по умолчанию она не становится.
     */
    @Transactional
    public Mono<WorkspaceEntity> createWorkspace(WorkspaceEntity workspace) {
        return Mono.deferContextual(Mono::just).flatMap(ctx -> {
            workspace.setCode(normalizeCode(workspace.getCode()));
            validator.validate(workspace);
            workspace.setId(null);
            workspace.setNextNumber(1L);
            workspace.setIsDefault(false);
            workspace.setAiExecution(!Boolean.FALSE.equals(workspace.getAiExecution()));
            workspace.setAiCheck(Boolean.TRUE.equals(workspace.getAiCheck()));
            return repository.existsByCode(workspace.getCode());
        }).flatMap(exists -> exists
                ? Mono.<WorkspaceEntity>error(duplicate(workspace.getCode()))
                : repository.save(workspace))
                .onErrorMap(DataIntegrityViolationException.class, e -> duplicate(workspace.getCode()))
                .doOnSuccess(saved -> log.info("Создана рабочая область {} ({})", saved.getId(), saved.getCode()))
                .doOnError(e -> log.error("Не удалось создать рабочую область {}: {}", workspace.getCode(), e.getMessage()));
    }

    /**
     * Меняет название, описание, владельца и «AI исполнение» по умолчанию (код и счётчик не меняются). Установка
     * {@code isDefault = true} переключает область по умолчанию; снять флаг у текущей области по умолчанию нельзя.
     */
    @Transactional
    public Mono<WorkspaceEntity> updateWorkspace(UUID id, WorkspaceEntity source) {
        return getById(id).flatMap(target -> {
            if (Objects.nonNull(source.getName())) {
                target.setName(source.getName());
            }
            if (Objects.nonNull(source.getDescription())) {
                target.setDescription(source.getDescription());
            }
            if (Objects.nonNull(source.getOwner())) {
                target.setOwner(source.getOwner());
            }
            if (Objects.nonNull(source.getAiExecution())) {
                target.setAiExecution(source.getAiExecution());
            }
            if (Objects.nonNull(source.getAiCheck())) {
                target.setAiCheck(source.getAiCheck());
            }
            validator.validate(target);
            boolean wasDefault = Boolean.TRUE.equals(target.getIsDefault());
            if (Boolean.FALSE.equals(source.getIsDefault()) && wasDefault) {
                return Mono.<WorkspaceEntity>error(new ImpossibleOperationException(
                        "Cannot unset the default workspace: " + id,
                        "Нельзя снять флаг у области по умолчанию: назначьте по умолчанию другую область"));
            }
            if (Boolean.TRUE.equals(source.getIsDefault()) && !wasDefault) {
                target.setIsDefault(true);
                return repository.clearDefault().then(repository.save(target));
            }
            return repository.save(target);
        }).doOnSuccess(saved -> log.info("Обновлена рабочая область {}", id))
                .doOnError(e -> log.error("Не удалось обновить рабочую область {}: {}", id, e.getMessage()));
    }

    /**
     * Удаляет область без задач; область по умолчанию удалить нельзя.
     */
    @Transactional
    public Mono<Void> deleteWorkspace(UUID id) {
        return getById(id).flatMap(workspace -> {
            if (Boolean.TRUE.equals(workspace.getIsDefault())) {
                return Mono.<Void>error(new ImpossibleOperationException("Cannot delete the default workspace: " + id,
                        "Нельзя удалить область по умолчанию: назначьте по умолчанию другую область"));
            }
            return repository.countTasks(id).flatMap(count -> count > 0
                    ? Mono.<Void>error(new ImpossibleOperationException(
                            "Workspace " + id + " has " + count + " tasks", "Нельзя удалить область, в которой есть задачи"))
                    : repository.deleteById(id));
        }).doOnSuccess(v -> log.info("Удалена рабочая область {}", id))
                .doOnError(e -> log.error("Не удалось удалить рабочую область {}: {}", id, e.getMessage()));
    }

    /**
     * Атомарно выдаёт следующий номер задачи области; вызывается в транзакции создания задачи.
     */
    public Mono<Long> allocateNumber(UUID workspaceId) {
        return repository.allocateNumber(workspaceId).switchIfEmpty(Mono.error(
                new NotFoundException("Workspace not found: " + workspaceId, "Рабочая область не найдена")));
    }

    private String normalizeCode(String code) {
        return Objects.isNull(code) ? null : code.trim().toUpperCase(Locale.ROOT);
    }

    private ImpossibleOperationException duplicate(String code) {
        return new ImpossibleOperationException("Workspace code already exists: " + code,
                "Рабочая область с кодом " + code + " уже существует");
    }
}
