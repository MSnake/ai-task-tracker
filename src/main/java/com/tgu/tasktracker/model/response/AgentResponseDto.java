package com.tgu.tasktracker.model.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Агент, доступный для запуска на этой машине.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Агент, установленный локально")
public class AgentResponseDto implements ResponseEntity {

    @Schema(description = "Идентификатор агента", example = "pi")
    private String id;

    @Schema(description = "Название агента", example = "pi")
    private String name;

    @Schema(description = "Используется по умолчанию (если у задачи агент не выбран)", example = "true")
    private Boolean isDefault;
}
