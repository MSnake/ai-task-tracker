package com.tgu.tasktracker.model.request;

import com.tgu.tasktracker.dao.model.type.TaskStatus;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Запрос на смену статуса задачи.
 */
@Getter
@Setter
@NoArgsConstructor
@Schema(description = "Запрос на смену статуса задачи")
public class TaskStatusRequestDto implements RequestEntity {

    @Schema(description = "Новый статус", example = "IN_PROGRESS", requiredMode = Schema.RequiredMode.REQUIRED)
    private TaskStatus status;
}
