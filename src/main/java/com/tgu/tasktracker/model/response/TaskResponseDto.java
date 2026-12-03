package com.tgu.tasktracker.model.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.type.TaskIconType;
import com.tgu.tasktracker.dao.model.type.TaskStatus;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Задача (в списке — со счётчиками вопросов, в карточке — с журналом вопросов).
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Задача")
public class TaskResponseDto implements ResponseEntity {

    @Schema(description = "Идентификатор задачи", accessMode = Schema.AccessMode.READ_ONLY)
    private UUID id;

    @Schema(description = "Заголовок", example = "Подготовить отчёт")
    private String title;

    @Schema(description = "Ключ задачи: код области и номер", example = "TEAM-7", accessMode = Schema.AccessMode.READ_ONLY)
    private String key;

    @Schema(description = "Рабочая область задачи", accessMode = Schema.AccessMode.READ_ONLY)
    private UUID workspaceId;

    @Schema(description = "Код рабочей области", example = "TEAM", accessMode = Schema.AccessMode.READ_ONLY)
    private String workspaceCode;

    @Schema(description = "Номер задачи в рабочей области", example = "7", accessMode = Schema.AccessMode.READ_ONLY)
    private Long number;

    @Schema(description = "Задача создана агентом через MCP (только у таких задач агент может менять исполнение)", example = "false", accessMode = Schema.AccessMode.READ_ONLY)
    private Boolean createdByAgent;

    @Schema(description = "Описание", example = "Собрать метрики за квартал")
    private String description;

    @Schema(description = "Статус", example = "BACKLOG")
    private TaskStatus status;

    @Schema(description = "Тип иконки", example = "DEFAULT")
    private TaskIconType iconType;

    @Schema(description = "Эмодзи-иконка (для типа EMOJI)", example = "🚀")
    private String iconEmoji;

    @Schema(description = "Адрес картинки-иконки (для типа IMAGE)", example = "/api/v1/task/0b6f.../icon")
    private String iconUrl;

    @Schema(description = "Решение задачи (Markdown); только в карточке задачи")
    private String solution;

    @Schema(description = "Артефакты выполнения: файлы и ссылки (только в карточке задачи)")
    private List<TaskArtifactResponseDto> artifacts;

    @Schema(description = "Последний комментарий задачи — замечания AI-Reviewer (доска показывает «есть замечания проверки» в Analyse)", example = "false")
    private Boolean reviewRejected;

    @Schema(description = "Комментарии задачи от старых к новым (только в карточке задачи)")
    private List<TaskCommentResponseDto> comments;

    @Schema(description = "AI исполнение: задачу выполняет AI-агент; false - ручное исполнение, агентам запрещено брать задачу в работу", example = "true")
    private Boolean aiExecution;

    @Schema(description = "AI-Review: результат проверяет AI-Reviewer; false - проверяет человек (Manual Check)", example = "false")
    private Boolean aiCheck;

    @Schema(description = "Выбранный для задачи агент исполнения; пусто - используется агент по умолчанию", example = "pi")
    private String agent;

    @Schema(description = "Выбранная для задачи модель LLM агента; пусто - модель агента по умолчанию",
            example = "openrouter/anthropic/claude-sonnet-5.5")
    private String agentModel;

    @Schema(description = "Дедлайн", format = "date-time")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant dueDate;

    @Schema(description = "Количество вопросов", accessMode = Schema.AccessMode.READ_ONLY)
    private Long questionsCount;

    @Schema(description = "Количество вопросов без ответа", accessMode = Schema.AccessMode.READ_ONLY)
    private Long unansweredQuestionsCount;

    @Schema(description = "Журнал вопросов-ответов (только в карточке задачи)")
    private List<TaskQuestionResponseDto> questions;

    @Schema(description = "Время создания", accessMode = Schema.AccessMode.READ_ONLY)
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant createTime;

    @Schema(description = "Время последнего изменения", accessMode = Schema.AccessMode.READ_ONLY)
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant lastModifyTime;
}
