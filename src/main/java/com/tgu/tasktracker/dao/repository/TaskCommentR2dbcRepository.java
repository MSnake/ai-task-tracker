package com.tgu.tasktracker.dao.repository;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.TaskCommentEntity;
import com.tgu.tasktracker.dao.model.projection.TaskRejectedCount;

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

    /**
     * Задачи, у которых самый поздний комментарий — замечания AI-Reviewer.
     */
    @Query("select c.task_id from task_comment c where c.kind = 'REVIEW_REJECTED' "
            + "and c.create_time = (select max(m.create_time) from task_comment m where m.task_id = c.task_id)")
    Flux<UUID> findTaskIdsWithLatestRejection();

    /**
     * Число комментариев «замечания» после последнего комментария человека по каждой задаче (у задач без отказов записи нет).
     */
    @Query("select c.task_id, count(*) as rounds from task_comment c where c.kind = 'REVIEW_REJECTED' "
            + "and c.create_time > coalesce((select max(h.create_time) from task_comment h "
            + "where h.task_id = c.task_id and h.author_type = 'HUMAN'), 0) group by c.task_id")
    Flux<TaskRejectedCount> countRejectedSinceHuman();

    @Modifying
    @Query("delete from task_comment where id = :id and task_id = :taskId")
    Mono<Integer> deleteByIdAndTaskId(UUID id, UUID taskId);
}
