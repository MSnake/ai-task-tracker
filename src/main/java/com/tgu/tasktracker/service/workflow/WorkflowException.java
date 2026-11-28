package com.tgu.tasktracker.service.workflow;

import com.tgu.tasktracker.exception.TrackerException;

/**
 * Ошибка разбора или подстановки {@code WORKFLOW.md}.
 */
public class WorkflowException extends TrackerException {

    public WorkflowException(String message) {
        super(message, "Некорректный WORKFLOW.md: " + message);
    }
}
