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

    String LIGHT_COLUMNS = "t.id, t.title, t.description, t.status, t.icon_type, t.icon_emoji, t.icon_content_type, t.due_date, "
            + "t.ai_execution, t.ai_check, t.agent, t.agent_model, t.workspace_id, t.number, t.created_by_agent, w.code as workspace_code, "
            + "t.create_time, t.create_user, t.last_modify_time, t.last_modify_user";

    @Query("select " + LIGHT_COLUMNS + " from task t join workspace w on w.id = t.workspace_id order by t.create_time, t.id")
    Flux<TaskEntity> findAllLight();

    @Query("select " + LIGHT_COLUMNS + " from task t join workspace w on w.id = t.workspace_id "
            + "where t.status = :status order by t.create_time, t.id")
    Flux<TaskEntity> findAllLightByStatus(String status);

    @Query("select " + LIGHT_COLUMNS + ", t.solution from task t join workspace w on w.id = t.workspace_id where t.id = :id")
    Mono<TaskEntity> findLightById(UUID id);

    /** Идентификатор задачи по коду области и номеру (ключ {@code TEAM-1}). */
    @Query("select t.id from task t join workspace w on w.id = t.workspace_id where w.code = :code and t.number = :number")
    Mono<UUID> findIdByKey(String code, long number);

    /** Производные запросы не знают про вычисляемую колонку {@code workspace_code}: базовые методы переопределены. */
    @Override
    @Query("select t.*, w.code as workspace_code from task t join workspace w on w.id = t.workspace_id where t.id = :id")
    Mono<TaskEntity> findById(UUID id);

    @Override
    @Query("select t.*, w.code as workspace_code from task t join workspace w on w.id = t.workspace_id order by t.create_time, t.id")
    Flux<TaskEntity> findAll();

    /** Полная задача, включая данные иконки, с кодом рабочей области. */
    @Query("select t.*, w.code as workspace_code from task t join workspace w on w.id = t.workspace_id where t.id = :id")
    Mono<TaskEntity> findFullById(UUID id);

    @Modifying
    @Query("update task set last_modify_time = :time, last_modify_user = :user where id = :id")
    Mono<Integer> touch(UUID id, long time, String user);
}
