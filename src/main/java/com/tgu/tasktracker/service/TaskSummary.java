package com.tgu.tasktracker.service;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;

/**
 * Задача со счётчиками вопросов и признаком «последний комментарий — замечания AI-Reviewer».
 */
public record TaskSummary(TaskEntity task, long questionsCount, long unansweredCount, boolean reviewRejected) {

    public TaskSummary(TaskEntity task, long questionsCount, long unansweredCount) {
        this(task, questionsCount, unansweredCount, false);
    }
}
