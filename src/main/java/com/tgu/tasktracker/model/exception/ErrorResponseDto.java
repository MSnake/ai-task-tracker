package com.tgu.tasktracker.model.exception;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Ответ с ошибкой.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Ошибка")
public class ErrorResponseDto {

    @Schema(description = "Код ошибки", example = "NOT_FOUND")
    private String error;

    @Schema(description = "Сообщение для пользователя", example = "Задача не найдена")
    private String message;
}
