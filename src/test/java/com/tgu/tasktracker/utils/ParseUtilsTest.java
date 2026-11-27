package com.tgu.tasktracker.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ValidationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Класс ParseUtils")
class ParseUtilsTest {

    @Test
    void testParseStatus() {
        assertEquals(TaskStatus.REVISION, ParseUtils.parseStatus("revision"));
        assertNull(ParseUtils.parseStatus(" "));
        assertThrows(ValidationException.class, () -> ParseUtils.parseStatus("UNKNOWN"));
    }

    @Test
    void testParseDueDate() {
        assertEquals(Instant.parse("2026-11-01T00:00:00Z"), ParseUtils.parseDueDate("2026-11-01"));
        assertEquals(Instant.parse("2026-11-01T10:15:00Z"), ParseUtils.parseDueDate("2026-11-01T10:15:00Z"));
        assertNull(ParseUtils.parseDueDate(null));
        assertThrows(ValidationException.class, () -> ParseUtils.parseDueDate("завтра"));
    }

    @Test
    void testParseUuid() {
        assertThrows(ValidationException.class, () -> ParseUtils.parseUuid("abc", "taskId"));
    }

    @Test
    void testIsUuid() {
        org.junit.jupiter.api.Assertions.assertTrue(ParseUtils.isUuid(" 11111111-1111-1111-1111-111111111111 "));
        org.junit.jupiter.api.Assertions.assertFalse(ParseUtils.isUuid("TEAM-1"));
        org.junit.jupiter.api.Assertions.assertFalse(ParseUtils.isUuid("abc"));
        org.junit.jupiter.api.Assertions.assertFalse(ParseUtils.isUuid(null));
    }

    @Test
    void testDecodeContent() {
        org.junit.jupiter.api.Assertions.assertArrayEquals(new byte[]{1, 2, 3}, ParseUtils.decodeContent("AQ ID\n", "base64"));
        org.junit.jupiter.api.Assertions.assertArrayEquals("Привет".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                ParseUtils.decodeContent("Привет", null));
        assertThrows(ValidationException.class, () -> ParseUtils.decodeContent("***", "base64"));
    }
}
