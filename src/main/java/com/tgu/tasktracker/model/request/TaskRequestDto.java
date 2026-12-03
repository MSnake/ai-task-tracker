package com.tgu.tasktracker.model.request;

import java.time.Instant;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.type.TaskStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Запрос на создание или редактирование задачи.
 */
@Getter
@Setter
@NoArgsConstructor
@Schema(description = "Запрос на создание или редактирование задачи")
public class TaskRequestDto implements RequestEntity {

    @Schema(description = "Заголовок задачи (до 200 символов)", example = "Подготовить отчёт",
            requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 200)
    private String title;

    @Schema(description = "Описание: что требуется сделать", example = "Собрать метрики за квартал",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String description;

    @Schema(description = "Статус; при создании по умолчанию BACKLOG, при редактировании не меняется, если не указан",
            example = "BACKLOG", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private TaskStatus status;

    @Schema(description = "Решение задачи в формате Markdown; при редактировании не меняется, если не указано (пустая строка очищает)",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String solution;

    @Schema(description = "AI исполнение (false - ручное исполнение, агентам запрещено брать задачу в работу); при создании, если не указано, берётся значение рабочей области, при редактировании не меняется, если не указана",
            example = "true", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private Boolean aiExecution;

    @Schema(description = "AI-Review: результат проверяет AI-Reviewer (false - проверяет человек); при создании, если не указано, берётся значение рабочей области, при редактировании не меняется, если не указано; при ручном исполнении всегда false",
            example = "false", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private Boolean aiCheck;

    @Schema(description = "Идентификатор агента исполнения; при редактировании не меняется, если не указан",
            example = "pi", requiredMode = Schema.RequiredMode.NOT_REQUIRED, maxLength = 32)
    private String agent;

    @Schema(description = "Модель LLM агента (provider/model); пустая строка сбрасывает на модель агента по умолчанию, "
            + "при редактировании не меняется, если не указана",
            example = "openrouter/anthropic/claude-sonnet-5.5", requiredMode = Schema.RequiredMode.NOT_REQUIRED, maxLength = 128)
    private String agentModel;

    @Schema(description = "Рабочая область задачи; обязательна при создании, при редактировании игнорируется (область не меняется)",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private UUID workspaceId;

    @Schema(description = "Дедлайн (ISO-8601, UTC); отсутствие значения снимает дедлайн",
            example = "2026-11-01T00:00:00Z", format = "date-time", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private Instant dueDate;
}
