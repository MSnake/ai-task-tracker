package com.tgu.tasktracker.dao.model.projection;

import java.util.UUID;

/**
 * Момент завершения последнего запуска агента по задаче (epoch millis).
 */
public record TaskLastRun(UUID taskId, Long finishedAt) {
}
