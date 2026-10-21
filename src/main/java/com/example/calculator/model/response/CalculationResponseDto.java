package com.example.calculator.model.response;

import com.example.calculator.dao.model.type.AngleUnit;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Результат вычисления.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Результат вычисления")
public class CalculationResponseDto implements ResponseEntity {

    @Schema(description = "Результат (12 значащих цифр)", example = "8.5")
    private String result;

    @Schema(description = "Исходное выражение", example = "sin(30)+2^3")
    private String expression;

    @Schema(description = "Единица угла", example = "DEG")
    private AngleUnit angleUnit;
}
