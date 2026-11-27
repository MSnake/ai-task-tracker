package com.tgu.tasktracker.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.tgu.tasktracker.exception.ValidationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Класс TaskKeyUtils")
class TaskKeyUtilsTest {

    @Nested
    @DisplayName("Формирование ключа")
    class Format {

        @Test
        @DisplayName("Склеивает код и номер через дефис")
        void testOk() {
            assertEquals("TEAM-7", TaskKeyUtils.format("TEAM", 7));
        }
    }

    @Nested
    @DisplayName("Разбор ключа")
    class Parse {

        @Test
        @DisplayName("Разбирает ключ и приводит код к верхнему регистру")
        void testOk() {
            TaskKeyUtils.ParsedKey key = TaskKeyUtils.parse("team-12");

            assertEquals("TEAM", key.code());
            assertEquals(12L, key.number());
        }

        @Test
        @DisplayName("Пробелы по краям игнорируются")
        void testTrim() {
            assertEquals(new TaskKeyUtils.ParsedKey("TEAMCVSI", 3), TaskKeyUtils.parse("  TEAMCVSI-3 "));
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"TEAM", "TEAM-", "TEAM-0", "TEAM-abc", "-1", "TOOLONGCODE1-1", "TEAM-1-2", "1ABC-1", "TE AM-1",
                "TEAM--1", "TEAM-+1", "TEAM-9999999999999999999"})
        @DisplayName("Неверный формат — ValidationException")
        void testInvalid(String key) {
            assertThrows(ValidationException.class, () -> TaskKeyUtils.parse(key));
        }
    }
}
