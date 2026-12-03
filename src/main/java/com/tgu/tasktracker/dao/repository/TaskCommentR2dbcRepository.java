package com.tgu.tasktracker.dao.repository;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.TaskCommentEntity;

import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Репозиторий комментариев к задачам.
 */
@Repository
public interface TaskCommentR2dbcRepository extends R2dbcRepository<TaskCommentEntity, UUID> {

    Flux<TaskCommentEntity> findByTaskIdOrderByCreateTimeAscIdAsc(UUID taskId);

    Mono<TaskCommentEntity> findByIdAndTaskId(UUID id, UUID taskId);

    @Modifying
    @Query("delete from task_comment where id = :id and task_id = :taskId")
    Mono<Integer> deleteByIdAndTaskId(UUID id, UUID taskId);
}
