package com.tgu.tasktracker.utils.validator;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.tgu.tasktracker.exception.ValidationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Класс QuestionTextValidator")
class QuestionTextValidatorTest {

    private final QuestionTextValidator validator = new QuestionTextValidator();

    @Test
    void testOk() {
        assertDoesNotThrow(() -> validator.validate("Какой сайт открыть? 🚀"));
    }

    @Test
    @DisplayName("Пустой текст")
    void testBlank() {
        assertThrows(ValidationException.class, () -> validator.validate("  "));
    }

    @Test
    @DisplayName("Нечитаемые символы U+FFFD отклоняются")
    void testReplacementChar() {
        assertThrows(ValidationException.class, () -> validator.validate("\uFFFD\uFFFD\uFFFD"));
    }
}
