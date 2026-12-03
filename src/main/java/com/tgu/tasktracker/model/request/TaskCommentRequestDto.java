package com.tgu.tasktracker.model.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Запрос на добавление комментария к задаче.
 */
@Getter
@Setter
@NoArgsConstructor
@Schema(description = "Запрос на добавление комментария к задаче")
public class TaskCommentRequestDto implements RequestEntity {

    @Schema(description = "Текст комментария, до 10000 символов", example = "Поправьте README",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String text;
}
