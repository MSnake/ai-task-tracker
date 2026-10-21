package com.tgu.tasktracker.model.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Запрос на установку эмодзи в качестве иконки.
 */
@Getter
@Setter
@NoArgsConstructor
@Schema(description = "Запрос на установку эмодзи в качестве иконки задачи")
public class TaskIconRequestDto implements RequestEntity {

    @Schema(description = "Эмодзи", example = "🚀", requiredMode = Schema.RequiredMode.REQUIRED)
    private String emoji;
}
