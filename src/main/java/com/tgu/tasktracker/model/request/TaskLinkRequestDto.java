package com.tgu.tasktracker.model.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Запрос на добавление ссылки на web-ресурс.
 */
@Getter
@Setter
@NoArgsConstructor
@Schema(description = "Запрос на добавление ссылки на web-ресурс к задаче")
public class TaskLinkRequestDto implements RequestEntity {

    @Schema(description = "Адрес (http или https)", example = "https://example.com/report",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String url;

    @Schema(description = "Название ссылки; по умолчанию — адрес", example = "Отчёт",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String name;
}
