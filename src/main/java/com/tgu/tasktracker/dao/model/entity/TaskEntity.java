package com.tgu.tasktracker.dao.model.entity;

import java.time.Instant;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.type.TaskIconType;
import com.tgu.tasktracker.dao.model.type.TaskStatus;

import org.springframework.data.annotation.ReadOnlyProperty;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Задача на канбан-доске.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Table("task")
public class TaskEntity extends BaseEntity {

    /** Поле БД - title. */
    @Column("title")
    private String title;

    /** Поле БД - description. */
    @Column("description")
    private String description;

    /** Поле БД - status. */
    @Column("status")
    private TaskStatus status;

    /** Поле БД - icon_type. */
    @Column("icon_type")
    private TaskIconType iconType;

    /** Поле БД - icon_emoji. */
    @Column("icon_emoji")
    private String iconEmoji;

    /** Поле БД - icon_content_type. */
    @Column("icon_content_type")
    private String iconContentType;

    /** Поле БД - icon_data. Не заполняется в запросах списка и карточки. */
    @Column("icon_data")
    private byte[] iconData;

    /** Поле БД - solution. Решение задачи в формате Markdown; не заполняется в запросе списка. */
    @Column("solution")
    private String solution;

    /** Поле БД - ai_execution. AI исполнение: задачу выполняет AI-агент; false - ручное исполнение, агентам запрещено брать задачу в работу. */
    @Column("ai_execution")
    private Boolean aiExecution;

    /** Поле БД - ai_check. AI-Review: результат проверяет AI-Reviewer; false - проверяет человек (Manual Check). */
    @Column("ai_check")
    private Boolean aiCheck;

    /** Поле БД - agent. Идентификатор агента исполнения; пусто - агент по умолчанию. */
    @Column("agent")
    private String agent;

    /** Поле БД - agent_model. Модель LLM агента (provider/model); пусто - модель агента по умолчанию. */
    @Column("agent_model")
    private String agentModel;

    /** Поле БД - due_date. */
    @Column("due_date")
    private Instant dueDate;

    /** Поле БД - workspace_id. Рабочая область задачи; не меняется после создания. */
    @Column("workspace_id")
    private UUID workspaceId;

    /** Поле БД - number. Номер задачи в рабочей области (ключ = код-номер). */
    @Column("number")
    private Long number;

    /** Поле БД - created_by_agent. Задача создана агентом через MCP: только у таких задач агент может менять исполнение. */
    @Column("created_by_agent")
    private Boolean createdByAgent;

    /** Код рабочей области; подгружается запросом (join), в БД не пишется. */
    @ReadOnlyProperty
    @Column("workspace_code")
    private String workspaceCode;
}
