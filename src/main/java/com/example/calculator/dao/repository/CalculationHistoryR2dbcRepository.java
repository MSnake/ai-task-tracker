package com.example.calculator.dao.repository;

import java.util.UUID;

import com.example.calculator.dao.model.entity.CalculationHistoryEntity;

import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Репозиторий истории вычислений.
 */
@Repository
public interface CalculationHistoryR2dbcRepository extends R2dbcRepository<CalculationHistoryEntity, UUID> {

    /** Последние записи сессии от новых к старым. */
    Flux<CalculationHistoryEntity> findBySessionIdOrderByCreateTimeDescIdDesc(UUID sessionId, Pageable pageable);

    /** Транзакционная advisory-блокировка по ключу (сериализует запись истории одной сессии). */
    @Modifying
    @Query("SELECT pg_advisory_xact_lock(hashtext(:key))")
    Mono<Integer> lockByKey(String key);

    /** Удаляет все записи сессии. */
    @Modifying
    @Query("DELETE FROM calculation_history WHERE session_id = :sessionId")
    Mono<Integer> deleteAllBySessionId(UUID sessionId);

    /** Удаляет все записи сессии, кроме последних {@code keep}. */
    @Modifying
    @Query("""
            DELETE FROM calculation_history
            WHERE session_id = :sessionId AND id NOT IN (
                SELECT id FROM calculation_history WHERE session_id = :sessionId
                ORDER BY create_time DESC, id DESC LIMIT :keep)
            """)
    Mono<Integer> trimBySessionId(UUID sessionId, int keep);
}
