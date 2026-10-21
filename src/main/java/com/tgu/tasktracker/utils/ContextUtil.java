package com.tgu.tasktracker.utils;

import java.util.Objects;

import reactor.util.context.ContextView;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Ключи и доступ к данным запроса в Reactor Context.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ContextUtil {

    /** Ключ идентификатора клиента. */
    public static final String CLIENT_ID_KEY = "clientId";

    /** Ключ идентификатора запроса. */
    public static final String REQUEST_ID_KEY = "requestId";

    /** Служебный пользователь для аудита (аутентификации в системе нет). */
    public static final String SYSTEM_USER = "system";

    /**
     * Возвращает пользователя для аудита: идентификатор клиента или служебное значение.
     */
    public static String getUser(ContextView ctx) {
        String clientId = ctx.getOrDefault(CLIENT_ID_KEY, null);
        return Objects.isNull(clientId) ? SYSTEM_USER : clientId;
    }
}
