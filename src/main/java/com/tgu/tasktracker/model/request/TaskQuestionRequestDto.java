package com.tgu.tasktracker.model.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Запрос на добавление вопроса к задаче.
 */
@Getter
@Setter
@NoArgsConstructor
@Schema(description = "Запрос на добавление вопроса к задаче")
public class TaskQuestionRequestDto implements RequestEntity {

    @Schema(description = "Текст вопроса", example = "Какой формат отчёта нужен?",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String text;
}
