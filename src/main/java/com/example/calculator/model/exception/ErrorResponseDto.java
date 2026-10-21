package com.example.calculator.model.exception;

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

    @Schema(description = "Код ошибки", example = "DIVISION_BY_ZERO")
    private String error;

    @Schema(description = "Сообщение для пользователя", example = "Деление на ноль")
    private String message;
}
