package com.tgu.tasktracker.service;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;

/**
 * Задача со счётчиками вопросов.
 */
public record TaskSummary(TaskEntity task, long questionsCount, long unansweredCount) {
}
