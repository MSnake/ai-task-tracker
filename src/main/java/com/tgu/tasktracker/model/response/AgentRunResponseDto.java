package com.tgu.tasktracker.model.response;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Результат запуска агента.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Результат запуска агента")
public class AgentRunResponseDto implements ResponseEntity {

    @Schema(description = "Задача, для которой запущен агент; пусто — запуск по всем задачам без метки Manual")
    private UUID taskId;

    @Schema(description = "Идентификатор процесса агента", example = "12345")
    private Long pid;

    @Schema(description = "Время запуска", accessMode = Schema.AccessMode.READ_ONLY)
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant startedAt;

    @Schema(description = "Файл журнала вывода агента", example = "logs/agent/agent-all-20261022-120000.log")
    private String logFile;
}
