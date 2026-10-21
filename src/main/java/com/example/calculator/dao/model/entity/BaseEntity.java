package com.example.calculator.dao.model.entity;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Базовая сущность: идентификатор и аудит-поля.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public abstract class BaseEntity {

    /** Поле БД - id. Генерируется базой данных. */
    @Id
    @Column("id")
    private UUID id;

    /** Поле БД - create_time. */
    @Column("create_time")
    private Instant createTime;

    /** Поле БД - create_user. */
    @Column("create_user")
    private String createUser;

    /** Поле БД - last_modify_time. */
    @Column("last_modify_time")
    private Instant lastModifyTime;

    /** Поле БД - last_modify_user. */
    @Column("last_modify_user")
    private String lastModifyUser;
}
