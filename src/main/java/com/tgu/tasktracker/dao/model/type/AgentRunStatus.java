package com.tgu.tasktracker.dao.model.type;

/**
 * Статус запуска агента.
 */
public enum AgentRunStatus {
    /** Агент работает. */
    RUNNING,
    /** Агент завершился с кодом 0. */
    SUCCESS,
    /** Агент завершился с ошибкой или не запустился. */
    FAILED,
    /** Запуск остановлен человеком или наблюдателем. */
    STOPPED
}
