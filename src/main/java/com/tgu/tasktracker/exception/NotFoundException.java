package com.tgu.tasktracker.exception;

/**
 * Объект не найден (HTTP 404).
 */
public class NotFoundException extends TrackerException {

    public NotFoundException(String message, String userMessage) {
        super(message, userMessage);
    }
}
