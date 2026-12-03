package com.tgu.tasktracker.dao.model.type;

/**
 * Тип запуска агента.
 */
public enum AgentRunKind {
    /** Исполнение задачи. */
    WORK,
    /** Проверка результата агентом AI-Reviewer. */
    REVIEW
}
