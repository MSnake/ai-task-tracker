package com.example.calculator.utils;

import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpCookie;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Разбор заголовков и cookie запроса.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RequestHeaderUtils {

    /** Имя cookie анонимной сессии. */
    public static final String SESSION_COOKIE = "CALC_SESSION";

    /**
     * Возвращает идентификатор сессии из cookie, если он присутствует и корректен.
     */
    public static Optional<UUID> parseSessionId(MultiValueMap<String, HttpCookie> cookies) {
        HttpCookie cookie = cookies.getFirst(SESSION_COOKIE);
        if (cookie == null || !StringUtils.hasText(cookie.getValue())) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(cookie.getValue()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
