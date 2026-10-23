package com.tgu.tasktracker.dao.repository;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;

import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Репозиторий задач. Запросы «Light» не загружают бинарные данные иконки.
 */
@Repository
public interface TaskR2dbcRepository extends R2dbcRepository<TaskEntity, UUID> {

    @Query("select id, title, description, status, icon_type, icon_emoji, icon_content_type, due_date, manual, agent, agent_model, "
            + "create_time, create_user, last_modify_time, last_modify_user from task order by create_time, id")
    Flux<TaskEntity> findAllLight();

    @Query("select id, title, description, status, icon_type, icon_emoji, icon_content_type, due_date, manual, agent, agent_model, "
            + "create_time, create_user, last_modify_time, last_modify_user from task "
            + "where status = :status order by create_time, id")
    Flux<TaskEntity> findAllLightByStatus(String status);

    @Query("select id, title, description, status, icon_type, icon_emoji, icon_content_type, due_date, manual, agent, agent_model, solution, "
            + "create_time, create_user, last_modify_time, last_modify_user from task where id = :id")
    Mono<TaskEntity> findLightById(UUID id);

    @Modifying
    @Query("update task set last_modify_time = :time, last_modify_user = :user where id = :id")
    Mono<Integer> touch(UUID id, long time, String user);
}
