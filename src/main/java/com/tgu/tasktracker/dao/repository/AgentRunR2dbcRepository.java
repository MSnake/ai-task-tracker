package com.tgu.tasktracker.dao.repository;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.projection.TaskLastRun;

import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Репозиторий запусков агентов.
 */
@Repository
public interface AgentRunR2dbcRepository extends R2dbcRepository<AgentRunEntity, UUID> {

    Flux<AgentRunEntity> findByActiveTrue();

    /**
     * Запуски по необязательным фильтрам, новые сверху.
     */
    @Query("select * from agent_run where (cast(:taskId as uuid) is null or task_id = :taskId) "
            + "and (cast(:status as varchar) is null or status = :status) "
            + "and (cast(:active as boolean) is null or active = :active) order by started_at desc")
    Flux<AgentRunEntity> search(UUID taskId, String status, Boolean active);

    /**
     * Переводит активный запуск в конечное состояние; завершённый не меняется.
     */
    @Modifying
    @Query("update agent_run set status = :status, active = false, exit_code = :exitCode, finished_at = :finishedAt, "
            + "error = :error, last_modify_time = (extract(epoch from now()) * 1000)::bigint "
            + "where id = :id and active = true")
    Mono<Integer> finishIfActive(UUID id, String status, Integer exitCode, Long finishedAt, String error);

    @Modifying
    @Query("update agent_run set stop_requested = true, last_modify_time = (extract(epoch from now()) * 1000)::bigint "
            + "where id = :id and active = true")
    Mono<Integer> requestStop(UUID id);

    @Modifying
    @Query("update agent_run set pid = :pid, last_modify_time = (extract(epoch from now()) * 1000)::bigint "
            + "where id = :id")
    Mono<Integer> updatePid(UUID id, Long pid);

    /**
     * Момент завершения последнего завершённого запуска по каждой задаче (запуски по всем задачам не учитываются).
     */
    @Query("select task_id, max(finished_at) as finished_at from agent_run "
            + "where task_id is not null and active = false and finished_at is not null group by task_id")
    Flux<TaskLastRun> findLastFinishedByTask();

    /**
     * Последний завершённый запуск по каждой задаче: момент завершения, статус и номер попытки.
     */
    @Query("select distinct on (task_id) task_id, finished_at, status, attempt from agent_run "
            + "where task_id is not null and active = false and finished_at is not null "
            + "order by task_id, finished_at desc")
    Flux<TaskLastRun> findLastRunByTask();
}
