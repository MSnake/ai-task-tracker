package com.tgu.tasktracker.model.response;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.tgu.tasktracker.dao.model.type.TaskArtifactType;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Артефакт выполнения задачи.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Артефакт выполнения задачи: файл или ссылка")
public class TaskArtifactResponseDto implements ResponseEntity {

    @Schema(description = "Идентификатор артефакта", accessMode = Schema.AccessMode.READ_ONLY)
    private UUID id;

    @Schema(description = "Идентификатор задачи", accessMode = Schema.AccessMode.READ_ONLY)
    private UUID taskId;

    @Schema(description = "Тип: FILE или LINK", example = "FILE")
    private TaskArtifactType type;

    @Schema(description = "Имя файла или название ссылки", example = "report.docx")
    private String name;

    @Schema(description = "Тип содержимого файла", example = "application/pdf")
    private String contentType;

    @Schema(description = "Размер файла, байт", example = "1024")
    private Long size;

    @Schema(description = "Адрес: для FILE — путь скачивания, для LINK — адрес web-ресурса",
            example = "/api/v1/task/0b6f.../artifact/7c1a.../download")
    private String url;

    @Schema(description = "Путь просмотра файла в браузере без скачивания; null для ссылок и файлов, которые нельзя открыть",
            example = "/api/v1/task/0b6f.../artifact/7c1a.../view")
    private String viewUrl;

    @Schema(description = "Время добавления", accessMode = Schema.AccessMode.READ_ONLY)
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant createTime;
}
