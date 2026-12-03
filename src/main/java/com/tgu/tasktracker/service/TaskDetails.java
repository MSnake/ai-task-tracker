package com.tgu.tasktracker.service;

import java.util.List;

import com.tgu.tasktracker.dao.model.entity.TaskArtifactEntity;
import com.tgu.tasktracker.dao.model.entity.TaskCommentEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;

/**
 * Задача вместе с журналом вопросов, артефактами и комментариями.
 */
public record TaskDetails(TaskEntity task, List<TaskQuestionEntity> questions, List<TaskArtifactEntity> artifacts,
                          List<TaskCommentEntity> comments) {

    public TaskDetails(TaskEntity task, List<TaskQuestionEntity> questions) {
        this(task, questions, List.of(), List.of());
    }

    public TaskDetails(TaskEntity task, List<TaskQuestionEntity> questions, List<TaskArtifactEntity> artifacts) {
        this(task, questions, artifacts, List.of());
    }
}
