package com.tgu.tasktracker.model.response;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Состояние диспетчера автозапуска агентов на этом экземпляре backend.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Состояние диспетчера автозапуска агентов")
public class AgentDispatcherResponseDto implements ResponseEntity {

    @Schema(description = "Включён ли автозапуск (app.agent.dispatcher.enabled)", example = "false",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean enabled;

    @Schema(description = "Пауза между опросами доски (ISO-8601)", example = "PT30S",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String interval;

    @Schema(description = "Время последнего тика на этом экземпляре; пусто, если тиков ещё не было",
            example = "2026-11-29T10:00:00Z", format = "date-time", nullable = true)
    private Instant lastTickAt;
}
