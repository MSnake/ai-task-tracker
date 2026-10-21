package com.tgu.tasktracker.service.entity;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;
import com.tgu.tasktracker.dao.model.projection.TaskQuestionCount;
import com.tgu.tasktracker.dao.repository.TaskQuestionR2dbcRepository;
import com.tgu.tasktracker.exception.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * CRUD-сервис вопросов задач.
 */
@Slf4j
@Service
public class TaskQuestionEntityService extends BaseEntityService<TaskQuestionEntity, UUID> {

    private final TaskQuestionR2dbcRepository repository;

    public TaskQuestionEntityService(TaskQuestionR2dbcRepository repository) {
        super(repository);
        this.repository = repository;
    }

    /**
     * Вопросы задачи от старых к новым.
     */
    public Flux<TaskQuestionEntity> findByTaskId(UUID taskId) {
        return repository.findByTaskIdOrderByCreateTimeAscIdAsc(taskId);
    }

    /**
     * Вопросы задачи без ответа от старых к новым.
     */
    public Flux<TaskQuestionEntity> findUnansweredByTaskId(UUID taskId) {
        return repository.findByTaskIdAndAnswerIsNullOrderByCreateTimeAscIdAsc(taskId);
    }

    /**
     * Вопрос задачи или {@link NotFoundException}.
     */
    public Mono<TaskQuestionEntity> getByIdAndTaskId(UUID id, UUID taskId) {
        return repository.findByIdAndTaskId(id, taskId).switchIfEmpty(Mono.error(
                new NotFoundException("Question not found: " + id + " in task " + taskId, "Вопрос не найден")));
    }

    /**
     * Удаляет вопрос вместе с ответом; если вопроса нет — {@link NotFoundException}.
     */
    @Transactional
    public Mono<Void> deleteByIdAndTaskId(UUID id, UUID taskId) {
        return repository.deleteByIdAndTaskId(id, taskId)
                .flatMap(deleted -> deleted > 0 ? Mono.<Void>empty() : Mono.error(
                        new NotFoundException("Question not found: " + id + " in task " + taskId, "Вопрос не найден")));
    }

    /**
     * Счётчики вопросов по всем задачам.
     */
    public Flux<TaskQuestionCount> countByTask() {
        return repository.countByTask();
    }
}
