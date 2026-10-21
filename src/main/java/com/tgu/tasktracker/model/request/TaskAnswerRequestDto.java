package com.tgu.tasktracker.model.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Запрос на ответ на вопрос.
 */
@Getter
@Setter
@NoArgsConstructor
@Schema(description = "Запрос на ответ на вопрос агента")
public class TaskAnswerRequestDto implements RequestEntity {

    @Schema(description = "Текст ответа", example = "PDF", requiredMode = Schema.RequiredMode.REQUIRED)
    private String answer;
}
