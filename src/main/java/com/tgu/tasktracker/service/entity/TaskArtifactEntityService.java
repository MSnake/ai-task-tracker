package com.tgu.tasktracker.service.entity;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.TaskArtifactEntity;
import com.tgu.tasktracker.dao.repository.TaskArtifactR2dbcRepository;
import com.tgu.tasktracker.exception.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * CRUD-сервис артефактов задач.
 */
@Slf4j
@Service
public class TaskArtifactEntityService extends BaseEntityService<TaskArtifactEntity, UUID> {

    private final TaskArtifactR2dbcRepository repository;

    public TaskArtifactEntityService(TaskArtifactR2dbcRepository repository) {
        super(repository);
        this.repository = repository;
    }

    /**
     * Артефакты задачи без содержимого файлов, от старых к новым.
     */
    public Flux<TaskArtifactEntity> findLightByTaskId(UUID taskId) {
        return repository.findLightByTaskId(taskId);
    }

    /**
     * Артефакт задачи (с содержимым) или {@link NotFoundException}.
     */
    public Mono<TaskArtifactEntity> getByIdAndTaskId(UUID id, UUID taskId) {
        return repository.findByIdAndTaskId(id, taskId).switchIfEmpty(Mono.error(notFound(id, taskId)));
    }

    /**
     * Удаляет артефакт; если его нет — {@link NotFoundException}.
     */
    @Transactional
    public Mono<Void> deleteByIdAndTaskId(UUID id, UUID taskId) {
        return repository.deleteByIdAndTaskId(id, taskId)
                .flatMap(deleted -> deleted > 0 ? Mono.<Void>empty() : Mono.error(notFound(id, taskId)));
    }

    private NotFoundException notFound(UUID id, UUID taskId) {
        return new NotFoundException("Artifact not found: " + id + " in task " + taskId, "Вложение не найдено");
    }
}
