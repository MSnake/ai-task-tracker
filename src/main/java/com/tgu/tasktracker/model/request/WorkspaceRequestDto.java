package com.tgu.tasktracker.model.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Запрос на создание или изменение рабочей области.
 */
@Getter
@Setter
@NoArgsConstructor
@Schema(description = "Запрос на создание или изменение рабочей области")
public class WorkspaceRequestDto implements RequestEntity {

    @Schema(description = "Код области: заглавные латинские буквы и цифры, первая — буква, до 10 символов; "
            + "задаётся при создании, при изменении игнорируется",
            example = "TEAM", requiredMode = Schema.RequiredMode.NOT_REQUIRED, maxLength = 10)
    private String code;

    @Schema(description = "Название области (до 128 символов)", example = "Команда разработки",
            requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 128)
    private String name;

    @Schema(description = "Описание области; при изменении не меняется, если не указано",
            example = "Основной продукт", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String description;

    @Schema(description = "Владелец области; пока всегда пусто", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String owner;

    @Schema(description = "Значение «AI исполнение» по умолчанию для новых задач области; при создании true, "
            + "при изменении не меняется, если не указано",
            example = "true", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private Boolean aiExecution;

    @Schema(description = "Значение «AI-Review» по умолчанию для новых задач области; при создании false, "
            + "при изменении не меняется, если не указано",
            example = "false", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private Boolean aiCheck;

    @Schema(description = "Сделать область областью по умолчанию (снимается с прежней); снять флаг у текущей нельзя",
            example = "false", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private Boolean isDefault;
}
