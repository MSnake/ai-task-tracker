package com.example.calculator.model.response;

import java.time.Instant;
import java.util.UUID;

import com.example.calculator.dao.model.type.AngleUnit;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Запись истории вычислений.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Запись истории вычислений")
public class HistoryItemResponseDto implements ResponseEntity {

    @Schema(description = "Идентификатор записи", accessMode = Schema.AccessMode.READ_ONLY)
    private UUID id;

    @Schema(description = "Выражение", example = "2+2")
    private String expression;

    @Schema(description = "Результат", example = "4")
    private String result;

    @Schema(description = "Единица угла", example = "DEG")
    private AngleUnit angleUnit;

    @Schema(description = "Время вычисления", accessMode = Schema.AccessMode.READ_ONLY)
    private Instant createdAt;
}
