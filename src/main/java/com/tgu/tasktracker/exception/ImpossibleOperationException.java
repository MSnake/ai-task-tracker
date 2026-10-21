package com.tgu.tasktracker.exception;

/**
 * Операция невозможна в текущем состоянии (HTTP 409).
 */
public class ImpossibleOperationException extends TrackerException {

    public ImpossibleOperationException(String message, String userMessage) {
        super(message, userMessage);
    }
}
