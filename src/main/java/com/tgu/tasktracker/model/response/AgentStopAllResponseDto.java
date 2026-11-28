package com.tgu.tasktracker.model.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Итог аварийной остановки всех активных запусков агентов.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Итог остановки всех активных запусков агентов")
public class AgentStopAllResponseDto implements ResponseEntity {

    @Schema(description = "Сколько запусков остановлено или поставлено на остановку (запуск другого экземпляра останавливает его владелец)",
            example = "2")
    private Integer stopped;
}
