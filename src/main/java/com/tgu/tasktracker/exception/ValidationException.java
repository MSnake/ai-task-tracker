package com.tgu.tasktracker.exception;

/**
 * Ошибка валидации данных (HTTP 422).
 */
public class ValidationException extends TrackerException {

    public ValidationException(String message, String userMessage) {
        super(message, userMessage);
    }
}
