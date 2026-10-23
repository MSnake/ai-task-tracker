package com.tgu.tasktracker.model.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Модель LLM, доступная агенту.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Модель LLM, доступная агенту")
public class AgentModelResponseDto implements ResponseEntity {

    @Schema(description = "Идентификатор модели в формате provider/model", example = "openrouter/anthropic/claude-sonnet-5.5")
    private String id;

    @Schema(description = "Модель агента по умолчанию (используется, если в задаче модель не выбрана)", example = "true")
    private Boolean isDefault;
}
