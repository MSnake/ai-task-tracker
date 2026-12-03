package com.tgu.tasktracker.dao.model.entity;

import org.springframework.data.annotation.ReadOnlyProperty;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Рабочая область: группа задач с кодом, по которому строится ключ задачи (например, {@code TEAM-1}).
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Table("workspace")
public class WorkspaceEntity extends BaseEntity {

    /** Поле БД - code. Код области (A-Z, 0-9, до 10 символов); после создания не меняется. */
    @Column("code")
    private String code;

    /** Поле БД - name. */
    @Column("name")
    private String name;

    /** Поле БД - description. */
    @Column("description")
    private String description;

    /** Поле БД - owner. Владелец области; пока всегда пусто. */
    @Column("owner")
    private String owner;

    /** Поле БД - ai_execution. Значение «AI исполнение» по умолчанию для новых задач области. */
    @Column("ai_execution")
    private Boolean aiExecution;

    /** Поле БД - ai_check. Значение «AI-Review» по умолчанию для новых задач области. */
    @Column("ai_check")
    private Boolean aiCheck;

    /** Поле БД - is_default. Область по умолчанию (ровно одна). */
    @Column("is_default")
    private Boolean isDefault;

    /** Поле БД - next_number. Следующий свободный номер задачи в области. */
    @Column("next_number")
    private Long nextNumber;

    /** Число задач в области; вычисляется запросом, в БД не пишется. */
    @ReadOnlyProperty
    @Column("tasks_count")
    private Long tasksCount;
}
