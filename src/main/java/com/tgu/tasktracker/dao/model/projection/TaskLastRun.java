package com.tgu.tasktracker.dao.model.projection;

import java.util.UUID;

/**
 * Последний завершённый запуск агента по задаче.
 *
 * @param taskId     идентификатор задачи
 * @param finishedAt момент завершения (epoch millis)
 * @param status     статус запуска (имя {@code AgentRunStatus})
 * @param attempt    номер попытки подряд
 * @param kind       тип запуска (имя {@code AgentRunKind})
 */
public record TaskLastRun(UUID taskId, Long finishedAt, String status, Integer attempt, String kind) {
}
