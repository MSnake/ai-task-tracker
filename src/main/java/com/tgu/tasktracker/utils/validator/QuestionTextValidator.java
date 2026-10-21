package com.tgu.tasktracker.utils.validator;

import com.tgu.tasktracker.exception.ValidationException;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Проверка текста вопроса или ответа: не должен быть пустым.
 */
@Component
public class QuestionTextValidator implements DefaultPayloadValidator<String> {

    @Override
    public void validate(String text) {
        if (!StringUtils.hasText(text)) {
            throw new ValidationException("Text must not be blank", "Текст не может быть пустым");
        }
    }
}
