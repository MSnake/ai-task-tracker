package com.tgu.tasktracker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.dao.model.type.TaskArtifactType;
import com.tgu.tasktracker.dao.model.type.TaskIconType;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.dao.repository.AgentRunR2dbcRepository;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.mcp.TaskMcpTools;
import com.tgu.tasktracker.model.response.TaskQuestionResponseDto;
import com.tgu.tasktracker.model.response.TaskResponseDto;
import com.tgu.tasktracker.service.TaskBoardService;
import com.tgu.tasktracker.service.ActorType;
import com.tgu.tasktracker.service.TaskDetails;
import com.tgu.tasktracker.service.entity.WorkspaceEntityService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DisplayName("Интеграционный тест с PostgreSQL (миграции, сценарий вопроса агента)")
class TaskTrackerIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.r2dbc.url", () -> "r2dbc:postgresql://" + POSTGRES.getHost() + ":"
                + POSTGRES.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT) + "/" + POSTGRES.getDatabaseName());
        registry.add("spring.r2dbc.username", POSTGRES::getUsername);
        registry.add("spring.r2dbc.password", POSTGRES::getPassword);
        registry.add("spring.liquibase.url", POSTGRES::getJdbcUrl);
        registry.add("spring.liquibase.user", POSTGRES::getUsername);
        registry.add("spring.liquibase.password", POSTGRES::getPassword);
    }

    @Autowired
    private TaskBoardService boardService;

    @Autowired
    private WorkspaceEntityService workspaceService;

    @Autowired
    private com.tgu.tasktracker.service.entity.TaskEntityService taskService;

    @Autowired
    private TaskMcpTools mcpTools;

    @Autowired
    private AgentRunR2dbcRepository runRepository;

    @Autowired
    private net.javacrumbs.shedlock.core.LockProvider lockProvider;

    private AgentRunEntity newRun(UUID taskId) {
        return AgentRunEntity.builder().taskId(taskId).agentId("pi").logFile("logs/agent/a.log").instanceId("test:1")
                .status(AgentRunStatus.RUNNING).active(true).stopRequested(false).startedAt(Instant.now()).build();
    }

    /** Создаёт задачу человеком в области TASK, которую создаёт миграция. */
    private Mono<TaskEntity> createInDefaultWorkspace(TaskEntity task) {
        return workspaceService.getByCode("TASK").flatMap(workspace -> {
            task.setWorkspaceId(workspace.getId());
            return boardService.createTask(task, ActorType.HUMAN);
        });
    }

    @Test
    @DisplayName("ShedLock: таблица shedlock создана миграцией, блокировка берётся один раз и снимается")
    void testShedlockTableCreated() {
        net.javacrumbs.shedlock.core.LockConfiguration config = new net.javacrumbs.shedlock.core.LockConfiguration(
                Instant.now(), "it-lock", java.time.Duration.ofSeconds(30), java.time.Duration.ZERO);
        java.util.Optional<net.javacrumbs.shedlock.core.SimpleLock> first = lockProvider.lock(config);
        assertTrue(first.isPresent());
        assertTrue(lockProvider.lock(config).isEmpty());
        first.get().unlock();
        java.util.Optional<net.javacrumbs.shedlock.core.SimpleLock> again = lockProvider.lock(config);
        assertTrue(again.isPresent());
        again.get().unlock();
    }

    @Test
    @DisplayName("agent_run: уникальность активных запусков, условное завершение, фильтры, каскадное удаление")
    void testAgentRunSchema() {
        TaskEntity task = createInDefaultWorkspace(TaskEntity.builder().title("Запуски").build()).block();
        assertNotNull(task);
        AgentRunEntity first = runRepository.save(newRun(task.getId())).block();
        assertNotNull(first);

        StepVerifier.create(runRepository.save(newRun(task.getId())))
                .expectError(DataIntegrityViolationException.class).verify();

        AgentRunEntity all = runRepository.save(newRun(null)).block();
        assertNotNull(all);
        StepVerifier.create(runRepository.save(newRun(null)))
                .expectError(DataIntegrityViolationException.class).verify();

        assertEquals(1, runRepository.finishIfActive(first.getId(), "SUCCESS", 0, System.currentTimeMillis(), null).block());
        assertEquals(0, runRepository.finishIfActive(first.getId(), "FAILED", 1, System.currentTimeMillis(), null).block());
        List<com.tgu.tasktracker.dao.model.projection.TaskLastRun> lastRuns = runRepository.findLastFinishedByTask().collectList().block();
        assertTrue(lastRuns.stream().anyMatch(r -> r.taskId().equals(task.getId()) && r.finishedAt() > 0));
        assertTrue(lastRuns.stream().noneMatch(r -> r.taskId() == null));
        com.tgu.tasktracker.dao.model.projection.TaskLastRun last = runRepository.findLastRunByTask().collectList().block()
                .stream().filter(r -> r.taskId().equals(task.getId())).findFirst().orElseThrow();
        assertEquals("SUCCESS", last.status());
        assertEquals(1, last.attempt());
        assertEquals(1, runRepository.requestStop(all.getId()).block());

        List<AgentRunEntity> active = runRepository.search(null, null, true).collectList().block();
        assertTrue(active.stream().allMatch(AgentRunEntity::getActive));
        assertTrue(active.stream().anyMatch(r -> r.getId().equals(all.getId()) && r.getStopRequested()));
        List<AgentRunEntity> finished = runRepository.search(task.getId(), "SUCCESS", null).collectList().block();
        assertEquals(1, finished.size());
        assertEquals(AgentRunStatus.SUCCESS, finished.get(0).getStatus());
        assertEquals(0, finished.get(0).getExitCode());

        assertEquals(1, runRepository.finishIfActive(all.getId(), "STOPPED", null, System.currentTimeMillis(), "стоп").block());
        boardService.deleteTask(task.getId()).block();
        assertEquals(0L, runRepository.search(task.getId(), null, null).count().block());
    }

    @Test
    @DisplayName("ask_question (авто-REVISION) -> wait_for_answer -> record_answer через MCP-инструменты")
    void testAgentScenario() {
        TaskResponseDto task = mcpTools.createTask("TASK", "Интеграция", "Описание", "2026-11-01", null);
        assertEquals(TaskStatus.BACKLOG, task.getStatus());
        assertEquals(TaskIconType.DEFAULT, task.getIconType());
        assertEquals(Instant.parse("2026-11-01T00:00:00Z"), task.getDueDate());

        String taskId = task.getId().toString();
        TaskMcpTools.AskQuestionResult asked = mcpTools.askQuestion(taskId, "Какой формат?");
        String questionId = asked.questionId().toString();
        assertNull(asked.question().getAnswer());

        TaskResponseDto afterAsk = mcpTools.getTask(taskId);
        assertEquals(1L, afterAsk.getUnansweredQuestionsCount());
        assertTrue(afterAsk.getLastModifyTime().compareTo(task.getLastModifyTime()) >= 0);

        assertEquals(TaskStatus.REVISION, mcpTools.getTask(taskId).getStatus());
        List<TaskResponseDto> revision = mcpTools.listTasks("REVISION", null);
        assertTrue(revision.stream().anyMatch(t -> t.getId().equals(task.getId())));
        assertEquals(1, mcpTools.getUnansweredQuestions(taskId).size());

        assertEquals(false, mcpTools.waitForAnswer(taskId, questionId, 1).answered());
        TaskQuestionResponseDto answered = mcpTools.recordAnswer(taskId, questionId, "PDF");
        assertEquals("PDF", answered.getAnswer());
        assertNotNull(answered.getAnswerTime());
        assertEquals(true, mcpTools.waitForAnswer(taskId, questionId, 1).answered());
        assertEquals(0, mcpTools.getUnansweredQuestions(taskId).size());
        assertEquals(0L, mcpTools.getTask(taskId).getUnansweredQuestionsCount());
    }

    @Test
    @DisplayName("Картинка-иконка хранится в БД, а список/карточка её не загружают")
    void testIcon() {
        TaskEntity created = createInDefaultWorkspace(TaskEntity.builder().title("С иконкой").build()).block();
        assertNotNull(created);

        boardService.setImageIcon(created.getId(), "image/png", new byte[]{1, 2, 3}).block();

        TaskEntity full = boardService.getIcon(created.getId()).block();
        assertNotNull(full);
        assertEquals(TaskIconType.IMAGE, full.getIconType());
        assertEquals(3, full.getIconData().length);

        TaskDetails details = boardService.getTask(created.getId()).block();
        assertNotNull(details);
        assertEquals(TaskIconType.IMAGE, details.task().getIconType());
        assertNull(details.task().getIconData());

        boardService.resetIcon(created.getId()).block();
        TaskEntity reset = boardService.getIcon(created.getId()).block();
        assertNotNull(reset);
        assertEquals(TaskIconType.DEFAULT, reset.getIconType());
        assertNull(reset.getIconData());
    }

    @Test
    @DisplayName("Редактирование не затирает иконку; удаление ответа и вопроса; каскад при удалении задачи")
    void testEditAndCascade() {
        TaskEntity created = createInDefaultWorkspace(TaskEntity.builder().title("Каскад").build()).block();
        assertNotNull(created);
        boardService.setEmojiIcon(created.getId(), "🚀").block();

        TaskEntity edited = boardService.updateTask(created.getId(),
                TaskEntity.builder().title("Каскад 2").description("d").dueDate(Instant.parse("2026-12-01T00:00:00Z")).build())
                .block();
        assertNotNull(edited);
        assertEquals("Каскад 2", edited.getTitle());
        assertEquals(TaskIconType.EMOJI, edited.getIconType());
        assertEquals(TaskStatus.BACKLOG, edited.getStatus());

        TaskQuestionEntity question = boardService.addQuestion(created.getId(),
                TaskQuestionEntity.builder().text("Вопрос?").build()).block();
        assertNotNull(question);
        boardService.setAnswer(created.getId(), question.getId(), "Ответ").block();
        TaskQuestionEntity noAnswer = boardService.deleteAnswer(created.getId(), question.getId()).block();
        assertNotNull(noAnswer);
        assertNull(noAnswer.getAnswer());
        assertNull(noAnswer.getAnswerTime());
        assertEquals("Вопрос?", noAnswer.getText());

        boardService.deleteQuestion(created.getId(), question.getId()).block();
        assertEquals(0, boardService.getTask(created.getId()).block().questions().size());

        boardService.addQuestion(created.getId(), TaskQuestionEntity.builder().text("Ещё?").build()).block();
        boardService.deleteTask(created.getId()).block();

        StepVerifier.create(boardService.getTask(created.getId())).expectError(NotFoundException.class).verify();
        StepVerifier.create(boardService.getUnansweredQuestions(created.getId()))
                .expectError(NotFoundException.class).verify();
    }

    @Test
    @DisplayName("Решение (Markdown) и артефакты: файл и ссылка хранятся в БД, список без содержимого, каскад при удалении")
    void testSolutionAndArtifacts() {
        TaskEntity created = createInDefaultWorkspace(TaskEntity.builder().title("Артефакты").build()).block();
        assertNotNull(created);
        UUID id = created.getId();

        boardService.setSolution(id, "## Итог\n\n- пункт").block();
        boardService.addFileArtifact(id, "report.md", "text/markdown", "# Отчёт".getBytes(StandardCharsets.UTF_8)).block();
        boardService.addLinkArtifact(id, "https://example.com/doc", "Документ").block();

        TaskDetails details = boardService.getTask(id).block();
        assertNotNull(details);
        assertEquals("## Итог\n\n- пункт", details.task().getSolution());
        assertEquals(2, details.artifacts().size());
        assertNull(details.artifacts().get(0).getData());

        var file = details.artifacts().stream().filter(a -> a.getType() == TaskArtifactType.FILE).findFirst().orElseThrow();
        var downloaded = boardService.getFileArtifact(id, file.getId()).block();
        assertNotNull(downloaded);
        assertEquals("# Отчёт", new String(downloaded.getData(), StandardCharsets.UTF_8));

        boardService.deleteArtifact(id, file.getId()).block();
        assertEquals(1, boardService.getTask(id).block().artifacts().size());

        boardService.deleteTask(id).block();
        StepVerifier.create(boardService.getTask(id)).expectError(NotFoundException.class).verify();
    }

    @Test
    @DisplayName("Рабочие области: запросы с числом задач, номера, область по умолчанию, ключ задачи")
    void testWorkspaces() {
        com.tgu.tasktracker.dao.model.entity.WorkspaceEntity base = workspaceService.getByCode("task").block();
        assertNotNull(base);
        org.junit.jupiter.api.Assertions.assertTrue(base.getIsDefault());

        com.tgu.tasktracker.dao.model.entity.WorkspaceEntity created = workspaceService.createWorkspace(
                com.tgu.tasktracker.dao.model.entity.WorkspaceEntity.builder().code("it1").name("Интеграция").build()).block();
        assertNotNull(created);
        org.junit.jupiter.api.Assertions.assertEquals("IT1", created.getCode());
        org.junit.jupiter.api.Assertions.assertEquals(1L, workspaceService.allocateNumber(created.getId()).block());
        org.junit.jupiter.api.Assertions.assertEquals(2L, workspaceService.allocateNumber(created.getId()).block());

        TaskEntity task = boardService.createTask(TaskEntity.builder().title("В области").workspaceId(created.getId()).build(),
                ActorType.HUMAN).block();
        assertNotNull(task);
        org.junit.jupiter.api.Assertions.assertEquals(3L, task.getNumber());
        org.junit.jupiter.api.Assertions.assertEquals(task.getId(), boardService.resolveTaskId("it1-3").block());
        org.junit.jupiter.api.Assertions.assertEquals("IT1", taskService.getById(task.getId()).block().getWorkspaceCode());
        org.junit.jupiter.api.Assertions.assertEquals(1L, workspaceService.getById(created.getId()).block().getTasksCount());
        org.junit.jupiter.api.Assertions.assertEquals(2, workspaceService.findAllWithTaskCount().collectList().block().size());
        org.junit.jupiter.api.Assertions.assertEquals(2, workspaceService.findAll().collectList().block().size());
        org.junit.jupiter.api.Assertions.assertNotNull(workspaceService.findById(created.getId()).block());

        workspaceService.updateWorkspace(created.getId(),
                com.tgu.tasktracker.dao.model.entity.WorkspaceEntity.builder().isDefault(true).build()).block();
        org.junit.jupiter.api.Assertions.assertFalse(workspaceService.getById(base.getId()).block().getIsDefault());
        org.junit.jupiter.api.Assertions.assertTrue(workspaceService.getById(created.getId()).block().getIsDefault());

        StepVerifier.create(workspaceService.deleteWorkspace(created.getId()))
                .expectError(com.tgu.tasktracker.exception.ImpossibleOperationException.class).verify();
        boardService.deleteTask(task.getId()).block();
    }
}
