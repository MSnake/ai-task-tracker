package com.tgu.tasktracker.utils.validator;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.exception.ValidationException;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Objects;

/**
 * Проверка полей задачи.
 */
@Component
public class TaskValidator implements DefaultPayloadValidator<TaskEntity> {

    /** Максимальная длина заголовка. */
    public static final int MAX_TITLE_LENGTH = 200;

    /** Максимальная длина идентификатора агента. */
    public static final int MAX_AGENT_LENGTH = 32;
    public static final int MAX_AGENT_MODEL_LENGTH = 128;
    /** Модель передаётся агенту аргументом команды: не может начинаться с «-» (иначе будет принята за флаг). */
    public static final String AGENT_MODEL_PATTERN = "[A-Za-z0-9~][A-Za-z0-9_.:/@~+#-]{0," + (MAX_AGENT_MODEL_LENGTH - 1) + "}";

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
        if (StringUtils.hasText(task.getAgent()) && !task.getAgent().matches("[A-Za-z0-9_.-]{1," + MAX_AGENT_LENGTH + "}")) {
            throw new ValidationException("Task agent id is invalid: " + task.getAgent(),
                    "Идентификатор агента должен состоять из латиницы, цифр и знаков _ . - (до " + MAX_AGENT_LENGTH + " символов)");
        }
        if (StringUtils.hasText(task.getAgentModel()) && !task.getAgentModel().matches(AGENT_MODEL_PATTERN)) {
            throw new ValidationException("Task agent model is invalid: " + task.getAgentModel(),
                    "Модель должна состоять из латиницы, цифр и знаков _ . : / @ ~ + # - (до "
                            + MAX_AGENT_MODEL_LENGTH + " символов) и не начинаться со знака -");
        }
        if (Objects.nonNull(task.getSolution()) && task.getSolution().indexOf(QuestionTextValidator.REPLACEMENT_CHAR) >= 0) {
            throw new ValidationException("Task solution contains invalid UTF-8 (U+FFFD)",
                    "Решение содержит нечитаемые символы: отправьте его в кодировке UTF-8");
        }
    }
}
