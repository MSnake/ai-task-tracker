package com.tgu.tasktracker.utils;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ValidationException;

import org.springframework.util.StringUtils;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Разбор строковых параметров (используется MCP-инструментами).
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ParseUtils {

    private static final java.util.regex.Pattern UUID_PATTERN = java.util.regex.Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    /**
     * Похоже ли значение на UUID (после обрезки пробелов).
     */
    public static boolean isUuid(String value) {
        return value != null && UUID_PATTERN.matcher(value.trim()).matches();
    }

    /**
     * Разбирает UUID; при ошибке — {@link ValidationException}.
     */
    public static UUID parseUuid(String value, String name) {
        try {
            return UUID.fromString(value == null ? "" : value.trim());
        } catch (IllegalArgumentException e) {
            throw new ValidationException("Invalid UUID in '" + name + "': " + value,
                    "Некорректный идентификатор: " + name);
        }
    }

    /**
     * Разбирает статус без учёта регистра; пустое значение даёт {@code null}.
     */
    public static TaskStatus parseStatus(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return TaskStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ValidationException("Unknown status '" + value + "'. Allowed: "
                    + Arrays.toString(TaskStatus.values()), "Неизвестный статус задачи");
        }
    }

    /**
     * Разбирает дедлайн: дата {@code yyyy-MM-dd} (начало дня UTC) или момент ISO-8601; пустое значение даёт {@code null}.
     */
    public static Instant parseDueDate(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String trimmed = value.trim();
        try {
            return trimmed.length() == 10
                    ? LocalDate.parse(trimmed).atStartOfDay(ZoneOffset.UTC).toInstant()
                    : Instant.parse(trimmed);
        } catch (DateTimeParseException e) {
            throw new ValidationException("Invalid dueDate '" + value + "', expected yyyy-MM-dd or ISO-8601 instant",
                    "Некорректная дата дедлайна");
        }
    }

    /**
     * Декодирует содержимое файла: {@code base64} или обычный текст (UTF-8, по умолчанию).
     */
    public static byte[] decodeContent(String content, String encoding) {
        if (content == null) {
            throw new ValidationException("File content is required", "Не передано содержимое файла");
        }
        if (StringUtils.hasText(encoding) && encoding.trim().equalsIgnoreCase("base64")) {
            try {
                return Base64.getDecoder().decode(content.replaceAll("[\\s]", ""));
            } catch (IllegalArgumentException e) {
                throw new ValidationException("Content is not valid base64", "Содержимое не является корректным base64");
            }
        }
        return content.getBytes(StandardCharsets.UTF_8);
    }
}
