package com.tgu.tasktracker;

import java.time.Instant;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;
import com.tgu.tasktracker.dao.model.type.TaskIconType;
import com.tgu.tasktracker.dao.model.type.TaskStatus;

/**
 * Вспомогательные методы тестов.
 */
public final class TestHelper {

    public static final UUID TASK_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    public static final UUID QUESTION_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    public static final Instant NOW = Instant.parse("2026-10-21T10:00:00Z");

    private TestHelper() {
    }

    public static TaskEntity createTestTask(TaskStatus status) {
        TaskEntity task = TaskEntity.builder()
                .title("Подготовить отчёт")
                .description("Собрать метрики")
                .status(status)
                .iconType(TaskIconType.DEFAULT)
                .build();
        task.setId(TASK_ID);
        task.setCreateTime(NOW);
        task.setLastModifyTime(NOW);
        return task;
    }

    public static TaskQuestionEntity createTestQuestion(String answer) {
        TaskQuestionEntity question = TaskQuestionEntity.builder()
                .taskId(TASK_ID)
                .text("Какой формат нужен?")
                .answer(answer)
                .answerTime(answer == null ? null : NOW)
                .build();
        question.setId(QUESTION_ID);
        question.setCreateTime(NOW);
        return question;
    }
}
