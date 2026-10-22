package com.tgu.tasktracker.service;

import java.util.List;

import com.tgu.tasktracker.dao.model.entity.TaskArtifactEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;

/**
 * Задача вместе с журналом вопросов и артефактами.
 */
public record TaskDetails(TaskEntity task, List<TaskQuestionEntity> questions, List<TaskArtifactEntity> artifacts) {

    public TaskDetails(TaskEntity task, List<TaskQuestionEntity> questions) {
        this(task, questions, List.of());
    }
}
