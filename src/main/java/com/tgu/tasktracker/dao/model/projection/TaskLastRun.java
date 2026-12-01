package com.tgu.tasktracker.dao.model.projection;

import java.util.UUID;

/**
 * Последний завершённый запуск агента по задаче.
 *
 * @param taskId     идентификатор задачи
 * @param finishedAt момент завершения (epoch millis)
 * @param status     статус запуска (имя {@code AgentRunStatus})
 * @param attempt    номер попытки подряд
 */
public record TaskLastRun(UUID taskId, Long finishedAt, String status, Integer attempt) {
}
