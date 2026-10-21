package com.tgu.tasktracker.dao.repository;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;
import com.tgu.tasktracker.dao.model.projection.TaskQuestionCount;

import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Репозиторий вопросов задач.
 */
@Repository
public interface TaskQuestionR2dbcRepository extends R2dbcRepository<TaskQuestionEntity, UUID> {

    Flux<TaskQuestionEntity> findByTaskIdOrderByCreateTimeAscIdAsc(UUID taskId);

    Flux<TaskQuestionEntity> findByTaskIdAndAnswerIsNullOrderByCreateTimeAscIdAsc(UUID taskId);

    Mono<TaskQuestionEntity> findByIdAndTaskId(UUID id, UUID taskId);

    @Modifying
    @Query("delete from task_question where id = :id and task_id = :taskId")
    Mono<Integer> deleteByIdAndTaskId(UUID id, UUID taskId);

    @Query("select task_id, count(*) as total, count(*) filter (where answer is null) as unanswered "
            + "from task_question group by task_id")
    Flux<TaskQuestionCount> countByTask();
}
