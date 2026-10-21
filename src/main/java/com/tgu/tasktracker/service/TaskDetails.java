package com.tgu.tasktracker.service;

import java.util.List;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;

/**
 * Задача вместе с журналом вопросов.
 */
public record TaskDetails(TaskEntity task, List<TaskQuestionEntity> questions) {
}
