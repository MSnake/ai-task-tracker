package com.tgu.tasktracker.dao.model.projection;

import java.util.UUID;

/**
 * Число отказов AI-Reviewer подряд по задаче (после последнего комментария человека).
 *
 * @param taskId идентификатор задачи
 * @param rounds число комментариев «замечания»
 */
public record TaskRejectedCount(UUID taskId, Long rounds) {
}
