package com.tgu.tasktracker.utils;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.tgu.tasktracker.exception.ValidationException;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Ключ задачи вида {@code TEAM-7}: код рабочей области и номер задачи в ней.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TaskKeyUtils {

    private static final Pattern KEY = Pattern.compile("^([A-Za-z][A-Za-z0-9]{0,9})-([0-9]{1,18})$");

    /** Разобранный ключ задачи. */
    public record ParsedKey(String code, long number) {
    }

    /**
     * Формирует ключ из кода области и номера задачи.
     */
    public static String format(String code, long number) {
        return code + "-" + number;
    }

    /**
     * Разбирает ключ; код приводится к верхнему регистру. Неверный формат или нулевой номер — {@link ValidationException}.
     */
    public static ParsedKey parse(String key) {
        Matcher matcher = Objects.isNull(key) ? null : KEY.matcher(key.trim());
        if (Objects.isNull(matcher) || !matcher.matches() || Long.parseLong(matcher.group(2)) < 1) {
            throw new ValidationException("Task key is invalid: " + key,
                    "Неверный ключ задачи: ожидается формат КОД-НОМЕР, например TEAM-1");
        }
        return new ParsedKey(matcher.group(1).toUpperCase(Locale.ROOT), Long.parseLong(matcher.group(2)));
    }
}
