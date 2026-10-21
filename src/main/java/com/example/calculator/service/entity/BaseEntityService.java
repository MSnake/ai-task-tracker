package com.example.calculator.service.entity;

import com.example.calculator.dao.model.entity.BaseEntity;

import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Базовый CRUD-сервис сущностей.
 */
@RequiredArgsConstructor
public abstract class BaseEntityService<E extends BaseEntity, ID> {

    private final R2dbcRepository<E, ID> repository;

    @Transactional
    public Mono<E> create(E entity) {
        return repository.save(entity);
    }

    @Transactional
    public Mono<E> update(E entity) {
        return repository.save(entity);
    }

    public Mono<E> findById(ID id) {
        return repository.findById(id);
    }

    public Flux<E> findAll() {
        return repository.findAll();
    }
}
