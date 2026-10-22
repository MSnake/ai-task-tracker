package com.tgu.tasktracker.model.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Запрос на запись решения задачи.
 */
@Getter
@Setter
@NoArgsConstructor
@Schema(description = "Запрос на запись решения задачи")
public class TaskSolutionRequestDto implements RequestEntity {

    @Schema(description = "Решение в формате Markdown; пустое значение очищает решение",
            example = "## Результат\n\nОтчёт готов.", requiredMode = Schema.RequiredMode.REQUIRED)
    private String solution;
}
