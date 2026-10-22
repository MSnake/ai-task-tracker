package com.tgu.tasktracker.utils.validator;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.exception.ValidationException;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Проверка полей задачи.
 */
@Component
public class TaskValidator implements DefaultPayloadValidator<TaskEntity> {

    /** Максимальная длина заголовка. */
    public static final int MAX_TITLE_LENGTH = 200;

    @Override
    public void validate(TaskEntity task) {
        if (!StringUtils.hasText(task.getTitle())) {
            throw new ValidationException("Task title is required", "Заголовок задачи обязателен");
        }
        if (task.getTitle().indexOf(QuestionTextValidator.REPLACEMENT_CHAR) >= 0) {
            throw new ValidationException("Task title contains invalid UTF-8 (U+FFFD)",
                    "Название содержит нечитаемые символы: отправьте его в кодировке UTF-8");
        }
        if (task.getTitle().length() > MAX_TITLE_LENGTH) {
            throw new ValidationException("Task title is too long: " + task.getTitle().length(),
                    "Заголовок задачи не должен быть длиннее " + MAX_TITLE_LENGTH + " символов");
        }
    }
}
