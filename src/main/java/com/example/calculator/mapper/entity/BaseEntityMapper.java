package com.example.calculator.mapper.entity;

import com.example.calculator.dao.model.entity.BaseEntity;

import org.mapstruct.MappingTarget;

/**
 * Базовый маппер сущностей.
 */
public interface BaseEntityMapper<E extends BaseEntity> {

    /**
     * Копирует изменяемые поля из {@code source} в {@code target}.
     */
    void patchEntityFromEntity(E source, @MappingTarget E target);
}
