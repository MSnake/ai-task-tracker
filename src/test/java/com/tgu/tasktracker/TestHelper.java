package com.tgu.tasktracker;

import java.time.Instant;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.entity.TaskCommentEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;
import com.tgu.tasktracker.dao.model.entity.WorkspaceEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.dao.model.type.TaskCommentAuthorType;
import com.tgu.tasktracker.dao.model.type.TaskCommentKind;
import com.tgu.tasktracker.dao.model.type.TaskIconType;
import com.tgu.tasktracker.dao.model.type.TaskStatus;

/**
 * Вспомогательные методы тестов.
 */
public final class TestHelper {

    public static final UUID TASK_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    public static final UUID QUESTION_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    public static final UUID COMMENT_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");
    public static final UUID RUN_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    public static final UUID WORKSPACE_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
    public static final String INSTANCE_ID = "host-a:8080";
    public static final Instant NOW = Instant.parse("2026-10-21T10:00:00Z");

    private TestHelper() {
    }

    public static TaskEntity createTestTask(TaskStatus status) {
        TaskEntity task = TaskEntity.builder()
                .title("Подготовить отчёт")
                .description("Собрать метрики")
                .status(status)
                .iconType(TaskIconType.DEFAULT)
                .workspaceId(WORKSPACE_ID)
                .workspaceCode("TEAM")
                .number(1L)
                .aiExecution(true)
                .createdByAgent(false)
                .build();
        task.setId(TASK_ID);
        task.setCreateTime(NOW);
        task.setLastModifyTime(NOW);
        return task;
    }

    public static WorkspaceEntity createTestWorkspace(boolean aiExecution) {
        return createTestWorkspace(aiExecution, false);
    }

    public static WorkspaceEntity createTestWorkspace(boolean aiExecution, boolean aiCheck) {
        WorkspaceEntity workspace = WorkspaceEntity.builder()
                .code("TEAM")
                .name("Команда разработки")
                .aiExecution(aiExecution)
                .aiCheck(aiCheck)
                .isDefault(false)
                .nextNumber(2L)
                .build();
        workspace.setId(WORKSPACE_ID);
        return workspace;
    }

    public static TaskCommentEntity createTestComment(TaskCommentKind kind) {
        TaskCommentEntity comment = TaskCommentEntity.builder()
                .taskId(TASK_ID)
                .authorType(kind == TaskCommentKind.COMMENT ? TaskCommentAuthorType.HUMAN : TaskCommentAuthorType.AI_REVIEWER)
                .kind(kind)
                .text("Нужно поправить README")
                .build();
        comment.setId(COMMENT_ID);
        comment.setCreateTime(NOW);
        return comment;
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

    /**
     * Запуск агента для {@link #TASK_ID}: активный ({@code RUNNING}) или завершённый в указанном статусе.
     */
    public static AgentRunEntity createTestRun(AgentRunStatus status, boolean active) {
        AgentRunEntity run = AgentRunEntity.builder()
                .taskId(TASK_ID)
                .agentId("pi")
                .model("anthropic/claude-sonnet")
                .pid(4242L)
                .logFile("logs/agent/agent-" + TASK_ID + "-20261121-100000.log")
                .instanceId(INSTANCE_ID)
                .status(status)
                .active(active)
                .stopRequested(false)
                .attempt(1)
                .startedAt(NOW)
                .build();
        run.setId(RUN_ID);
        run.setCreateTime(NOW);
        run.setLastModifyTime(NOW);
        return run;
    }
}
