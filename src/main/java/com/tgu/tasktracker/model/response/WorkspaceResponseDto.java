package com.tgu.tasktracker.model.response;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Рабочая область.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Рабочая область")
public class WorkspaceResponseDto implements ResponseEntity {

    @Schema(description = "Идентификатор области", accessMode = Schema.AccessMode.READ_ONLY)
    private UUID id;

    @Schema(description = "Код области; не меняется после создания", example = "TEAM", accessMode = Schema.AccessMode.READ_ONLY)
    private String code;

    @Schema(description = "Название", example = "Команда разработки")
    private String name;

    @Schema(description = "Описание", example = "Основной продукт")
    private String description;

    @Schema(description = "Владелец; пока всегда пусто")
    private String owner;

    @Schema(description = "Значение «AI исполнение» по умолчанию для новых задач области", example = "true")
    private Boolean aiExecution;

    @Schema(description = "Значение «AI-Review» по умолчанию для новых задач области", example = "false")
    private Boolean aiCheck;

    @Schema(description = "Область по умолчанию (ровно одна)", example = "false")
    private Boolean isDefault;

    @Schema(description = "Число задач в области", example = "8", accessMode = Schema.AccessMode.READ_ONLY)
    private Long tasksCount;

    @Schema(description = "Время создания", format = "date-time", accessMode = Schema.AccessMode.READ_ONLY)
    private Instant createTime;

    @Schema(description = "Время последнего изменения", format = "date-time", accessMode = Schema.AccessMode.READ_ONLY)
    private Instant lastModifyTime;
}
