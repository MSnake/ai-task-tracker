package com.tgu.tasktracker.utils.validator;

import com.tgu.tasktracker.exception.ValidationException;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Проверка текста вопроса или ответа: не пустой и корректно закодирован.
 */
@Component
public class QuestionTextValidator implements DefaultPayloadValidator<String> {

    /** Символ замены, в который декодер превращает байты в неверной кодировке. */
    public static final char REPLACEMENT_CHAR = '\uFFFD';

    @Override
    public void validate(String text) {
        if (!StringUtils.hasText(text)) {
            throw new ValidationException("Text must not be blank", "Текст не может быть пустым");
        }
        if (text.indexOf(REPLACEMENT_CHAR) >= 0) {
            throw new ValidationException("Text contains invalid UTF-8 (U+FFFD); send the request as UTF-8",
                    "Текст содержит нечитаемые символы: отправьте его в кодировке UTF-8");
        }
    }
}
