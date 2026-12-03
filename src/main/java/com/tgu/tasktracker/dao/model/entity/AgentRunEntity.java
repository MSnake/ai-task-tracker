package com.tgu.tasktracker.dao.model.entity;

import java.time.Instant;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.type.AgentRunKind;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;

import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Запуск ИИ-агента: над какой задачей, каким агентом, с каким результатом.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Table("agent_run")
public class AgentRunEntity extends BaseEntity {

    /** Поле БД - task_id. Пусто для запуска по всем задачам. */
    @Column("task_id")
    private UUID taskId;

    /** Поле БД - agent_id. */
    @Column("agent_id")
    private String agentId;

    /** Поле БД - model. */
    @Column("model")
    private String model;

    /** Поле БД - pid. */
    @Column("pid")
    private Long pid;

    /** Поле БД - log_file. */
    @Column("log_file")
    private String logFile;

    /** Поле БД - instance_id. Экземпляр backend, запустивший агента. */
    @Column("instance_id")
    private String instanceId;

    /** Поле БД - status. */
    @Column("status")
    private AgentRunStatus status;

    /** Поле БД - active. */
    @Column("active")
    private Boolean active;

    /** Поле БД - stop_requested. */
    @Column("stop_requested")
    private Boolean stopRequested;

    /** Поле БД - exit_code. */
    @Column("exit_code")
    private Integer exitCode;

    /** Поле БД - started_at. */
    @Column("started_at")
    private Instant startedAt;

    /** Поле БД - finished_at. */
    @Column("finished_at")
    private Instant finishedAt;

    /** Поле БД - error. */
    @Column("error")
    private String error;

    /** Поле БД - attempt. Номер попытки подряд для задачи: 1 — первая, больше 1 — автоматический повтор после сбоя. */
    @Builder.Default
    @Column("attempt")
    private Integer attempt = 1;

    /** Поле БД - kind. Тип запуска: исполнение задачи или проверка AI-Reviewer. */
    @Builder.Default
    @Column("kind")
    private AgentRunKind kind = AgentRunKind.WORK;

    /** Поле БД - review_approved. Вердикт проверки: true - замечаний нет, false - есть замечания; пусто, пока вердикта нет. */
    @Column("review_approved")
    private Boolean reviewApproved;

    /** Поле БД - directory_path. Каталог задачи, в котором запущен агент; пусто у запусков без задачи. */
    @Column("directory_path")
    private String directoryPath;
}
