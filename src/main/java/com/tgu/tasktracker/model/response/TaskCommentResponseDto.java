package com.tgu.tasktracker.model.response;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.tgu.tasktracker.dao.model.type.TaskCommentAuthorType;
import com.tgu.tasktracker.dao.model.type.TaskCommentKind;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Комментарий к задаче.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Комментарий к задаче: человека или вердикт AI-Reviewer")
public class TaskCommentResponseDto implements ResponseEntity {

    @Schema(description = "Идентификатор комментария", accessMode = Schema.AccessMode.READ_ONLY)
    private UUID id;

    @Schema(description = "Идентификатор задачи", accessMode = Schema.AccessMode.READ_ONLY)
    private UUID taskId;

    @Schema(description = "Автор: человек или AI-Reviewer", example = "HUMAN")
    private TaskCommentAuthorType authorType;

    @Schema(description = "Вид: обычный комментарий или вердикт AI-Reviewer", example = "COMMENT")
    private TaskCommentKind kind;

    @Schema(description = "Текст комментария", example = "Поправьте README")
    private String text;

    @Schema(description = "Время создания", accessMode = Schema.AccessMode.READ_ONLY)
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant createTime;
}
