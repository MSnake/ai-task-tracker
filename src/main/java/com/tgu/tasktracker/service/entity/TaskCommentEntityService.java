package com.tgu.tasktracker.service.entity;

import java.util.Map;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.TaskCommentEntity;
import com.tgu.tasktracker.dao.model.projection.TaskRejectedCount;
import com.tgu.tasktracker.dao.repository.TaskCommentR2dbcRepository;
import com.tgu.tasktracker.exception.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * CRUD-сервис комментариев к задачам.
 */
@Slf4j
@Service
public class TaskCommentEntityService extends BaseEntityService<TaskCommentEntity, UUID> {

    private final TaskCommentR2dbcRepository repository;

    public TaskCommentEntityService(TaskCommentR2dbcRepository repository) {
        super(repository);
        this.repository = repository;
    }

    /**
     * Комментарии задачи от старых к новым.
     */
    public Flux<TaskCommentEntity> findByTaskId(UUID taskId) {
        return repository.findByTaskIdOrderByCreateTimeAscIdAsc(taskId);
    }

    /**
     * Идентификаторы задач, у которых последний комментарий — замечания AI-Reviewer.
     */
    public Flux<UUID> findTaskIdsWithLatestRejection() {
        return repository.findTaskIdsWithLatestRejection();
    }

    /**
     * Число отказов AI-Reviewer подряд по задачам: комментарии «замечания» после последнего комментария человека.
     */
    public Mono<Map<UUID, Long>> countRejectedSinceHuman() {
        return repository.countRejectedSinceHuman().collectMap(TaskRejectedCount::taskId, TaskRejectedCount::rounds);
    }

    /**
     * Комментарий задачи или {@link NotFoundException}.
     */
    public Mono<TaskCommentEntity> getByIdAndTaskId(UUID id, UUID taskId) {
        return repository.findByIdAndTaskId(id, taskId).switchIfEmpty(Mono.error(
                new NotFoundException("Comment not found: " + id + " in task " + taskId, "Комментарий не найден")));
    }

    /**
     * Удаляет комментарий; если его нет — {@link NotFoundException}.
     */
    @Transactional
    public Mono<Void> deleteByIdAndTaskId(UUID id, UUID taskId) {
        return repository.deleteByIdAndTaskId(id, taskId)
                .flatMap(deleted -> deleted > 0 ? Mono.<Void>empty() : Mono.error(
                        new NotFoundException("Comment not found: " + id + " in task " + taskId, "Комментарий не найден")));
    }
}
