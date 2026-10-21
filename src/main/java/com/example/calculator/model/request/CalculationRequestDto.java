package com.example.calculator.model.request;

import com.example.calculator.dao.model.type.AngleUnit;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Запрос на вычисление выражения.
 */
@Getter
@Setter
@NoArgsConstructor
@Schema(description = "Запрос на вычисление выражения")
public class CalculationRequestDto implements RequestEntity {

    @Schema(description = "Выражение", example = "sin(30)+2^3", requiredMode = Schema.RequiredMode.REQUIRED)
    private String expression;

    @Schema(description = "Единица угла, по умолчанию DEG", example = "DEG",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private AngleUnit angleUnit = AngleUnit.DEG;
}
