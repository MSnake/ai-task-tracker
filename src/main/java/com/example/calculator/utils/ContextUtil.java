package com.example.calculator.utils;

import java.util.Objects;
import java.util.UUID;

import reactor.util.context.ContextView;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Ключи и доступ к данным запроса в Reactor Context.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ContextUtil {

    /** Ключ идентификатора анонимной сессии. */
    public static final String SESSION_ID_KEY = "sessionId";

    /** Ключ идентификатора запроса. */
    public static final String REQUEST_ID_KEY = "requestId";

    /** Пользователь для аудита, если сессия неизвестна. */
    public static final String SYSTEM_USER = "system";

    public static UUID getSessionId(ContextView ctx) {
        return ctx.get(SESSION_ID_KEY);
    }

    public static String getUser(ContextView ctx) {
        UUID sessionId = ctx.getOrDefault(SESSION_ID_KEY, null);
        return Objects.isNull(sessionId) ? SYSTEM_USER : sessionId.toString();
    }
}
