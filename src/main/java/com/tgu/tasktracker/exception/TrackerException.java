package com.tgu.tasktracker.exception;

import lombok.Getter;

/**
 * Базовое исключение приложения.
 * {@code message} — для логов и разработчика (английский), {@code userMessage} — для пользователя (русский).
 */
@Getter
public class TrackerException extends RuntimeException {

    private final String userMessage;

    public TrackerException(String message, String userMessage) {
        super(message);
        this.userMessage = userMessage;
    }
}
