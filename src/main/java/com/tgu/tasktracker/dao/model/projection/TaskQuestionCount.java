package com.tgu.tasktracker.dao.model.projection;

import java.util.UUID;

/**
 * Количество вопросов задачи: всего и без ответа.
 */
public record TaskQuestionCount(UUID taskId, long total, long unanswered) {
}
