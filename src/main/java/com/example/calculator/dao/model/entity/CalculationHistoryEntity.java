package com.example.calculator.dao.model.entity;

import java.util.UUID;

import com.example.calculator.dao.model.type.AngleUnit;

import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Запись истории вычислений.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Table("calculation_history")
public class CalculationHistoryEntity extends BaseEntity {

    /** Поле БД - session_id. */
    @Column("session_id")
    private UUID sessionId;

    /** Поле БД - expression. */
    @Column("expression")
    private String expression;

    /** Поле БД - result. */
    @Column("result")
    private String result;

    /** Поле БД - angle_unit. */
    @Column("angle_unit")
    private AngleUnit angleUnit;
}
