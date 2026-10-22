package com.tgu.tasktracker.dao.repository;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.TaskArtifactEntity;

import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Репозиторий артефактов. Запрос списка не загружает содержимое файлов.
 */
@Repository
public interface TaskArtifactR2dbcRepository extends R2dbcRepository<TaskArtifactEntity, UUID> {

    @Query("select id, task_id, type, name, content_type, size, url, create_time, create_user, "
            + "last_modify_time, last_modify_user from task_artifact where task_id = :taskId "
            + "order by create_time, id")
    Flux<TaskArtifactEntity> findLightByTaskId(UUID taskId);

    Mono<TaskArtifactEntity> findByIdAndTaskId(UUID id, UUID taskId);

    @Modifying
    @Query("delete from task_artifact where id = :id and task_id = :taskId")
    Mono<Integer> deleteByIdAndTaskId(UUID id, UUID taskId);
}
