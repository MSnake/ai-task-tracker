package com.tgu.tasktracker.model.response;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.tgu.tasktracker.dao.model.type.AgentRunKind;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Запуск агента: результат запуска и строка списка запусков.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Запуск агента")
public class AgentRunResponseDto implements ResponseEntity {

    @Schema(description = "Идентификатор запуска", accessMode = Schema.AccessMode.READ_ONLY)
    private UUID id;

    @Schema(description = "Задача, для которой запущен агент; пусто — запуск по всем задачам с AI-исполнением")
    private UUID taskId;

    @Schema(description = "Каталог задачи, в котором работает агент", example = "workspaces/TEAM/TEAM-1")
    private String directoryPath;

    @Schema(description = "Ключ задачи (TEAM-1); заполняется в списке запусков", example = "TEAM-1", accessMode = Schema.AccessMode.READ_ONLY)
    private String taskKey;

    @Schema(description = "Название задачи; заполняется в списке запусков", accessMode = Schema.AccessMode.READ_ONLY)
    private String taskTitle;

    @Schema(description = "Идентификатор агента", example = "pi")
    private String agentId;

    @Schema(description = "Модель LLM в формате provider/model; пусто — модель агента по умолчанию",
            example = "anthropic/claude-sonnet")
    private String model;

    @Schema(description = "Идентификатор процесса агента на хосте экземпляра-владельца", example = "12345")
    private Long pid;

    @Schema(description = "Статус запуска", example = "RUNNING")
    private AgentRunStatus status;

    @Schema(description = "Признак активного запуска: true при старте, false при любом завершении", example = "true")
    private Boolean active;

    @Schema(description = "Запрошена остановка; её выполнит экземпляр-владелец процесса", example = "false")
    private Boolean stopRequested;

    @Schema(description = "Код завершения процесса; пусто, пока агент работает или остановлен", example = "0")
    private Integer exitCode;

    @Schema(description = "Время запуска", accessMode = Schema.AccessMode.READ_ONLY)
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant startedAt;

    @Schema(description = "Время завершения; пусто, пока запуск активен", accessMode = Schema.AccessMode.READ_ONLY)
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant finishedAt;

    @Schema(description = "Причина неуспеха или остановки", example = "Нет активности в логе дольше PT30M")
    private String error;

    @Schema(description = "Файл журнала вывода агента", example = "logs/agent/agent-all-20261022-120000.log")
    private String logFile;

    @Schema(description = "Экземпляр backend, запустивший агента", example = "host-a:8080")
    private String instanceId;

    @Schema(description = "Номер попытки подряд для задачи: 1 — первая, больше 1 — автоматический повтор после сбоя", example = "2")
    private Integer attempt;

    @Schema(description = "Тип запуска: WORK - исполнение, REVIEW - проверка AI-Reviewer", example = "WORK")
    private AgentRunKind kind;

    @Schema(description = "Вердикт проверки (только REVIEW): true - замечаний нет, false - есть замечания; пусто, пока вердикта нет",
            example = "true")
    private Boolean reviewApproved;

    @Schema(description = "Лимит попыток из политики WORKFLOW.md; заполняется в списке запусков", example = "3",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Integer maxAttempts;
}
