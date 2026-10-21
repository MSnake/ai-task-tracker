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
 * Вопрос агента и ответ на него.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Вопрос агента и ответ человека")
public class TaskQuestionResponseDto implements ResponseEntity {

    @Schema(description = "Идентификатор вопроса", accessMode = Schema.AccessMode.READ_ONLY)
    private UUID id;

    @Schema(description = "Идентификатор задачи", accessMode = Schema.AccessMode.READ_ONLY)
    private UUID taskId;

    @Schema(description = "Текст вопроса", example = "Какой формат отчёта нужен?")
    private String text;

    @Schema(description = "Время создания вопроса", accessMode = Schema.AccessMode.READ_ONLY)
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant createTime;

    @Schema(description = "Текст ответа; отсутствует, если ответа нет", example = "PDF")
    private String answer;

    @Schema(description = "Время ответа", accessMode = Schema.AccessMode.READ_ONLY)
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant answerTime;
}
