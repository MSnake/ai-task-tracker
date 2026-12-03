package com.tgu.tasktracker.service;

import java.util.List;

import com.tgu.tasktracker.dao.model.entity.TaskArtifactEntity;
import com.tgu.tasktracker.dao.model.entity.TaskCommentEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.TaskCommentKind;
import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;

/**
 * Задача вместе с журналом вопросов, артефактами и комментариями.
 */
public record TaskDetails(TaskEntity task, List<TaskQuestionEntity> questions, List<TaskArtifactEntity> artifacts,
                          List<TaskCommentEntity> comments) {

    /**
     * Последний комментарий задачи — замечания AI-Reviewer (комментарий человека или успешный вердикт снимают признак).
     */
    public boolean reviewRejected() {
        return !comments.isEmpty() && comments.get(comments.size() - 1).getKind() == TaskCommentKind.REVIEW_REJECTED;
    }

    public TaskDetails(TaskEntity task, List<TaskQuestionEntity> questions) {
        this(task, questions, List.of(), List.of());
    }

    public TaskDetails(TaskEntity task, List<TaskQuestionEntity> questions, List<TaskArtifactEntity> artifacts) {
        this(task, questions, artifacts, List.of());
    }
}
