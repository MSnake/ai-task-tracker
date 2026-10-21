package com.example.calculator.service.entity;

import java.util.UUID;

import com.example.calculator.config.properties.AppProperties;
import com.example.calculator.dao.model.entity.CalculationHistoryEntity;
import com.example.calculator.dao.repository.CalculationHistoryR2dbcRepository;

import org.springframework.data.domain.PageRequest;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * CRUD-сервис истории вычислений.
 */
@Slf4j
@Service
public class CalculationHistoryEntityService extends BaseEntityService<CalculationHistoryEntity, UUID> {

    private final CalculationHistoryR2dbcRepository repository;
    private final TransactionalOperator transactionalOperator;
    private final DatabaseClient databaseClient;
    private final AppProperties properties;

    public CalculationHistoryEntityService(CalculationHistoryR2dbcRepository repository,
                                           TransactionalOperator transactionalOperator,
                                           DatabaseClient databaseClient,
                                           AppProperties properties) {
        super(repository);
        this.repository = repository;
        this.transactionalOperator = transactionalOperator;
        this.databaseClient = databaseClient;
        this.properties = properties;
    }

    /**
     * Последние записи сессии от новых к старым; лимит ограничивается диапазоном [1; max-per-session].
     */
    public Flux<CalculationHistoryEntity> findLastBySessionId(UUID sessionId, int limit) {
        int size = Math.max(1, Math.min(limit, properties.getHistory().getMaxPerSession()));
        return repository.findBySessionIdOrderByCreateTimeDescIdDesc(sessionId, PageRequest.of(0, size));
    }

    /**
     * Удаляет историю сессии.
     */
    public Mono<Void> deleteBySessionId(UUID sessionId) {
        return transactionalOperator.transactional(repository.deleteAllBySessionId(sessionId))
                .doOnSuccess(count -> log.info("История сессии {} очищена, удалено записей: {}", sessionId, count))
                .then();
    }

    /**
     * Сохраняет запись и обрезает историю сессии до лимита в одной транзакции.
     * Параллельные записи одной сессии сериализуются advisory-блокировкой.
     */
    public Mono<CalculationHistoryEntity> saveAndTrim(CalculationHistoryEntity entity) {
        UUID sessionId = entity.getSessionId();
        Mono<CalculationHistoryEntity> chain = databaseClient
                .sql("SELECT pg_advisory_xact_lock(hashtext(:key))")
                .bind("key", sessionId.toString())
                .fetch().rowsUpdated()
                .then(create(entity))
                .flatMap(saved -> repository
                        .trimBySessionId(sessionId, properties.getHistory().getMaxPerSession())
                        .thenReturn(saved));
        return transactionalOperator.transactional(chain);
    }
}
