package com.tgu.tasktracker.mapper.function;

import com.tgu.tasktracker.mapper.entity.TaskEntityMapper;
import com.tgu.tasktracker.mapper.entity.TaskArtifactEntityMapper;
import com.tgu.tasktracker.mapper.entity.TaskCommentEntityMapper;
import com.tgu.tasktracker.mapper.entity.TaskQuestionEntityMapper;
import com.tgu.tasktracker.model.response.TaskResponseDto;
import com.tgu.tasktracker.service.TaskDetails;
import com.tgu.tasktracker.service.TaskSummary;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Маппер составных результатов сервиса доски в {@link TaskResponseDto}.
 */
@Component
@RequiredArgsConstructor
public class TaskResultMapper {

    private final TaskEntityMapper taskMapper;
    private final TaskQuestionEntityMapper questionMapper;
    private final TaskArtifactEntityMapper artifactMapper;
    private final TaskCommentEntityMapper commentMapper;

    /**
     * Задача с журналом вопросов и счётчиками.
     */
    public TaskResponseDto detailsToResponseDto(TaskDetails details) {
        TaskResponseDto dto = taskMapper.entityToResponseDto(details.task());
        dto.setQuestions(details.questions().stream().map(questionMapper::entityToResponseDto).toList());
        dto.setArtifacts(details.artifacts().stream().map(artifactMapper::entityToResponseDto).toList());
        dto.setReviewRejected(details.reviewRejected());
        dto.setComments(details.comments().stream().map(commentMapper::entityToResponseDto).toList());
        dto.setQuestionsCount((long) details.questions().size());
        dto.setUnansweredQuestionsCount(details.questions().stream().filter(q -> q.getAnswer() == null).count());
        return dto;
    }

    /**
     * Задача со счётчиками вопросов, без журнала.
     */
    public TaskResponseDto summaryToResponseDto(TaskSummary summary) {
        TaskResponseDto dto = taskMapper.entityToResponseDto(summary.task());
        dto.setQuestionsCount(summary.questionsCount());
        dto.setUnansweredQuestionsCount(summary.unansweredCount());
        dto.setReviewRejected(summary.reviewRejected());
        return dto;
    }
}
