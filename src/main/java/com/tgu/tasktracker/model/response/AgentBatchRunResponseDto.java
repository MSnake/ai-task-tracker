package com.tgu.tasktracker.model.response;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Итог пакетного запуска агентов по задачам рабочей области или всех областей.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Итог пакетного запуска агентов")
public class AgentBatchRunResponseDto implements ResponseEntity {

    @Schema(description = "Запущенные агенты (по одному на задачу)")
    private List<AgentRunResponseDto> runs;

    @Schema(description = "Сколько задач подошло для запуска (с AI-исполнением, подходящий статус, без активного запуска)", example = "8")
    private int eligible;

    @Schema(description = "Сколько агентов запущено", example = "3")
    private int started;

    @Schema(description = "Сколько задач не удалось запустить (например, сбой хука создания каталога)", example = "0")
    private int failed;

    @Schema(description = "Сколько подходящих задач не запущено из-за лимита одновременных запусков", example = "5")
    private int skippedByLimit;
}
