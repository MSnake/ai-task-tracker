package com.tgu.tasktracker.mapper.entity;

import com.tgu.tasktracker.dao.model.entity.BaseEntity;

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
