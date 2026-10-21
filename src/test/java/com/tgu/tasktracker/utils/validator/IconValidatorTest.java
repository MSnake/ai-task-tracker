package com.tgu.tasktracker.utils.validator;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.exception.ValidationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Класс IconValidator")
class IconValidatorTest {

    private final IconValidator validator = new IconValidator(new AppProperties());

    @Nested
    @DisplayName("Картинка")
    class Image {

        @Test
        void testOk() {
            assertDoesNotThrow(() -> validator.validate(new IconPayload("image/png", new byte[10])));
            assertDoesNotThrow(() -> validator.validate(new IconPayload("IMAGE/SVG+XML", new byte[10])));
            assertDoesNotThrow(() -> validator.validate(new IconPayload("image/webp", new byte[1024 * 1024])));
        }

        @Test
        @DisplayName("Неподдерживаемый тип")
        void testUnsupportedType() {
            ValidationException e = assertThrows(ValidationException.class,
                    () -> validator.validate(new IconPayload("image/gif", new byte[10])));
            assertEquals("Неподдерживаемый тип файла. Допустимы png, jpg, webp и svg", e.getUserMessage());
        }

        @Test
        @DisplayName("Тип не указан")
        void testNoType() {
            assertThrows(ValidationException.class, () -> validator.validate(new IconPayload(null, new byte[10])));
        }

        @Test
        @DisplayName("Размер больше 1 МБ")
        void testTooLarge() {
            ValidationException e = assertThrows(ValidationException.class,
                    () -> validator.validate(new IconPayload("image/png", new byte[1024 * 1024 + 1])));
            assertEquals("Размер файла превышает 1 МБ", e.getUserMessage());
        }

        @Test
        @DisplayName("Пустой файл")
        void testEmpty() {
            assertThrows(ValidationException.class, () -> validator.validate(new IconPayload("image/png", new byte[0])));
        }
    }

    @Nested
    @DisplayName("Эмодзи")
    class Emoji {

        @Test
        void testOk() {
            assertDoesNotThrow(() -> validator.validateEmoji("🚀"));
        }

        @Test
        void testBlankOrTooLong() {
            assertThrows(ValidationException.class, () -> validator.validateEmoji(" "));
            assertThrows(ValidationException.class, () -> validator.validateEmoji("x".repeat(17)));
        }
    }
}
