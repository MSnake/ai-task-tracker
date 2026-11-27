package com.tgu.tasktracker.utils.validator;

import com.tgu.tasktracker.dao.model.entity.WorkspaceEntity;
import com.tgu.tasktracker.exception.ValidationException;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Проверка полей рабочей области.
 */
@Component
public class WorkspaceValidator implements DefaultPayloadValidator<WorkspaceEntity> {

    /** Максимальная длина кода области. */
    public static final int MAX_CODE_LENGTH = 10;

    /** Максимальная длина названия. */
    public static final int MAX_NAME_LENGTH = 128;

    /** Максимальная длина описания. */
    public static final int MAX_DESCRIPTION_LENGTH = 4000;

    /** Код области: заглавная латинская буква и до 9 заглавных латинских букв или цифр. */
    public static final String CODE_PATTERN = "[A-Z][A-Z0-9]{0," + (MAX_CODE_LENGTH - 1) + "}";

    @Override
    public void validate(WorkspaceEntity workspace) {
        if (!StringUtils.hasText(workspace.getCode()) || !workspace.getCode().matches(CODE_PATTERN)) {
            throw new ValidationException("Workspace code is invalid: " + workspace.getCode(),
                    "Код области: заглавные латинские буквы и цифры, первая — буква, не длиннее "
                            + MAX_CODE_LENGTH + " символов");
        }
        if (!StringUtils.hasText(workspace.getName())) {
            throw new ValidationException("Workspace name is required", "Название области обязательно");
        }
        if (workspace.getName().length() > MAX_NAME_LENGTH) {
            throw new ValidationException("Workspace name is too long: " + workspace.getName().length(),
                    "Название области не должно быть длиннее " + MAX_NAME_LENGTH + " символов");
        }
        if (StringUtils.hasText(workspace.getDescription())
                && workspace.getDescription().length() > MAX_DESCRIPTION_LENGTH) {
            throw new ValidationException("Workspace description is too long: " + workspace.getDescription().length(),
                    "Описание области не должно быть длиннее " + MAX_DESCRIPTION_LENGTH + " символов");
        }
    }
}
