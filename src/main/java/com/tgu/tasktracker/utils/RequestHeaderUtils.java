package com.tgu.tasktracker.utils;

import java.util.Optional;

import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Разбор заголовков запроса.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RequestHeaderUtils {

    /** Заголовок с идентификатором клиента (необязательный). */
    public static final String CLIENT_ID_HEADER = "X-Client-Id";

    private static final int MAX_CLIENT_ID_LENGTH = 64;

    /**
     * Возвращает идентификатор клиента из заголовков, если он задан.
     */
    public static Optional<String> parseClientId(MultiValueMap<String, String> headers) {
        String value = headers.getFirst(CLIENT_ID_HEADER);
        if (!StringUtils.hasText(value)) {
            return Optional.empty();
        }
        String trimmed = value.trim();
        return Optional.of(trimmed.length() > MAX_CLIENT_ID_LENGTH ? trimmed.substring(0, MAX_CLIENT_ID_LENGTH) : trimmed);
    }
}
