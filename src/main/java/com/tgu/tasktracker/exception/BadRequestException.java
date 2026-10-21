package com.tgu.tasktracker.exception;

/**
 * Некорректный запрос (HTTP 400).
 */
public class BadRequestException extends TrackerException {

    public BadRequestException(String message, String userMessage) {
        super(message, userMessage);
    }
}
