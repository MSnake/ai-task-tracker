package com.tgu.tasktracker.dao.repository;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.WorkspaceEntity;

import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Репозиторий рабочих областей.
 */
@Repository
public interface WorkspaceR2dbcRepository extends R2dbcRepository<WorkspaceEntity, UUID> {

    Mono<Boolean> existsByCode(String code);

    /**
     * Запросы выбирают {@code tasks_count} явно: производные запросы включали бы вычисляемую колонку, которой нет в таблице.
     */
    String WITH_COUNT = "select w.*, (select count(*) from task t where t.workspace_id = w.id) as tasks_count from workspace w";

    @Query(WITH_COUNT + " where w.code = :code")
    Mono<WorkspaceEntity> findByCode(String code);

    @Query(WITH_COUNT + " order by w.create_time, w.id")
    Flux<WorkspaceEntity> findAllWithTaskCount();

    @Override
    @Query(WITH_COUNT + " order by w.create_time, w.id")
    Flux<WorkspaceEntity> findAll();

    @Query(WITH_COUNT + " where w.id = :id")
    Mono<WorkspaceEntity> findWithTaskCountById(UUID id);

    @Override
    @Query(WITH_COUNT + " where w.id = :id")
    Mono<WorkspaceEntity> findById(UUID id);

    @Query("select count(*) from task where workspace_id = :id")
    Mono<Long> countTasks(UUID id);

    /** Снимает флаг области по умолчанию у всех областей. */
    @Modifying
    @Query("update workspace set is_default = false where is_default")
    Mono<Integer> clearDefault();

    /** Атомарно выдаёт следующий номер задачи области; пусто, если области нет. */
    @Query("update workspace set next_number = next_number + 1 where id = :id returning next_number - 1")
    Mono<Long> allocateNumber(UUID id);
}
