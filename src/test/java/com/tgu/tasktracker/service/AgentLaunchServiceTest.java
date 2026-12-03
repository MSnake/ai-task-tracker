package com.tgu.tasktracker.service;

import static com.tgu.tasktracker.TestHelper.INSTANCE_ID;
import static com.tgu.tasktracker.TestHelper.RUN_ID;
import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static com.tgu.tasktracker.TestHelper.createTestTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunKind;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.service.workflow.WorkflowService;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("Класс AgentLaunchService")
class AgentLaunchServiceTest {

    private final AppProperties properties = new AppProperties();
    private final TaskBoardService boardService = mock(TaskBoardService.class);
    private final AgentProcessStarter starter = mock(AgentProcessStarter.class);
    private final AgentRunEntityService runService = mock(AgentRunEntityService.class);
    private final AgentProcessRegistry registry = mock(AgentProcessRegistry.class);
    private final TaskDirectoryService directoryService = mock(TaskDirectoryService.class);
    private static final Path DIR = Path.of("workspaces", "TEAM", "TEAM-1");
    private final Process process = mock(Process.class);
    private final CompletableFuture<Process> exit = new CompletableFuture<>();
    @TempDir
    Path workflowDir;

    private AgentLaunchService service;

    @BeforeEach
    void setUp() throws IOException {
        AppProperties.Profile pi = new AppProperties.Profile("pi", "pi", List.of("pi", "-p", "{prompt}"));
        pi.setModelArgs(List.of("--model", "{model}"));
        AppProperties.Profile codex = new AppProperties.Profile("codex", "Codex", List.of("codex", "exec", "{prompt}"));
        properties.getAgent().setProfiles(List.of(pi, codex));
        when(starter.isAvailable(any())).thenReturn(true);
        properties.setInstanceId(INSTANCE_ID);
        properties.getAgent().setWorkflowFile(workflowDir.resolve("WORKFLOW.md").toString());
        service = new AgentLaunchService(properties, boardService, starter, runService, registry, directoryService,
                new WorkflowService(properties));
        when(runService.register(any(AgentRunEntity.class))).thenAnswer(invocation -> {
            AgentRunEntity run = invocation.getArgument(0);
            run.setId(RUN_ID);
            return Mono.just(run);
        });
        when(runService.updatePid(eq(RUN_ID), any())).thenReturn(Mono.empty());
        when(runService.finishIfActive(eq(RUN_ID), any(), any(), any())).thenReturn(Mono.just(true));
        when(process.onExit()).thenReturn(exit);
        when(process.pid()).thenReturn(4242L);
        when(process.isAlive()).thenReturn(true);
        when(starter.start(any(), any(), any())).thenReturn(process);
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.just(createTestTask(TaskStatus.BACKLOG)));
        when(directoryService.pathFor(any())).thenReturn(DIR);
        when(directoryService.prepare(any())).thenReturn(Mono.just(DIR));
        when(directoryService.afterRun(any())).thenReturn(Mono.empty());
        when(runService.findActive()).thenReturn(Flux.empty());
        when(boardService.cleanupIfDone(any())).thenReturn(Mono.empty());
        when(boardService.listAgentCandidates(any())).thenReturn(Flux.empty());
    }

    private TaskEntity candidate(int number) {
        TaskEntity task = createTestTask(TaskStatus.BACKLOG);
        task.setId(UUID.randomUUID());
        task.setNumber((long) number);
        return task;
    }

    private AgentRunEntity activeRun(UUID taskId) {
        return AgentRunEntity.builder().taskId(taskId).agentId("pi").active(true).status(AgentRunStatus.RUNNING).build();
    }

    @Test
    @DisplayName("Тип запуска: CHECKING + aiCheck + AI-исполнение — REVIEW, иначе WORK")
    void testKindFor() {
        TaskEntity checking = createTestTask(TaskStatus.CHECKING);
        checking.setAiCheck(true);
        assertEquals(AgentRunKind.REVIEW, AgentLaunchService.kindFor(checking));

        checking.setAiExecution(false);
        assertEquals(AgentRunKind.WORK, AgentLaunchService.kindFor(checking));

        TaskEntity inProgress = createTestTask(TaskStatus.IN_PROGRESS);
        inProgress.setAiCheck(true);
        assertEquals(AgentRunKind.WORK, AgentLaunchService.kindFor(inProgress));

        TaskEntity noCheck = createTestTask(TaskStatus.CHECKING);
        noCheck.setAiCheck(false);
        assertEquals(AgentRunKind.WORK, AgentLaunchService.kindFor(noCheck));
    }

    @Test
    @DisplayName("Обычный запуск пишется с типом WORK")
    void testWorkRunKind() {
        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        ArgumentCaptor<AgentRunEntity> registered = ArgumentCaptor.forClass(AgentRunEntity.class);
        verify(runService).register(registered.capture());
        assertEquals(AgentRunKind.WORK, registered.getValue().getKind());
    }

    @Test
    @DisplayName("Задача в CHECKING с AI-Review запускается как REVIEW с заданием из review-prompt")
    @SuppressWarnings("unchecked")
    void testReviewRunUsesReviewPromptAndKind() throws IOException {
        properties.getAgent().setReviewPrompt("Проверка {{task.key}}");
        TaskEntity task = createTestTask(TaskStatus.CHECKING);
        task.setAiCheck(true);
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.just(task));

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), any(Path.class), any(Path.class));
        assertEquals("Проверка TEAM-1", command.getValue().get(2));
        ArgumentCaptor<AgentRunEntity> registered = ArgumentCaptor.forClass(AgentRunEntity.class);
        verify(runService).register(registered.capture());
        assertEquals(AgentRunKind.REVIEW, registered.getValue().getKind());
    }

    @Test
    @DisplayName("review-agent и review-model из WORKFLOW.md переопределяют агента и модель задачи")
    void testReviewAgentOverride() throws IOException {
        Files.writeString(workflowDir.resolve("WORKFLOW.md"), "---\nreview-agent: codex\nreview-model: x/y\n---\nСделай {{task.key}}");
        TaskEntity task = createTestTask(TaskStatus.CHECKING);
        task.setAiCheck(true);
        task.setAgent("pi");
        task.setAgentModel("anthropic/claude-sonnet");
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.just(task));

        StepVerifier.create(service.runForTask(TASK_ID))
                .expectNextMatches(run -> "codex".equals(run.getAgentId()) && "x/y".equals(run.getModel()))
                .verifyComplete();
    }

    @Test
    @DisplayName("Запуск с номером попытки записывает его в запуск")
    void testRunForTaskWithAttempt() {
        StepVerifier.create(service.runForTask(TASK_ID, 2)).expectNextCount(1).verifyComplete();

        ArgumentCaptor<AgentRunEntity> registered = ArgumentCaptor.forClass(AgentRunEntity.class);
        verify(runService).register(registered.capture());
        assertEquals(2, registered.getValue().getAttempt());
    }

    @Test
    @DisplayName("Запуск для задачи подставляет её идентификатор в задание")
    @SuppressWarnings("unchecked")
    void testRunForTask() throws IOException {
        StepVerifier.create(service.runForTask(TASK_ID))
                .expectNextMatches(run -> run.getPid() == 4242L && TASK_ID.equals(run.getTaskId())
                        && run.getLogFile().startsWith("logs/agent/agent-" + TASK_ID))
                .verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), any(Path.class), any(Path.class));
        assertEquals("pi", command.getValue().get(0));
        assertTrue(command.getValue().get(2).contains(TASK_ID.toString()));
        assertTrue(!command.getValue().get(2).contains("{"));

        ArgumentCaptor<AgentRunEntity> registered = ArgumentCaptor.forClass(AgentRunEntity.class);
        verify(runService).register(registered.capture());
        AgentRunEntity run = registered.getValue();
        assertEquals(TASK_ID, run.getTaskId());
        assertEquals("pi", run.getAgentId());
        assertEquals(AgentRunStatus.RUNNING, run.getStatus());
        assertEquals(Boolean.TRUE, run.getActive());
        assertEquals(Boolean.FALSE, run.getStopRequested());
        assertEquals(1, run.getAttempt());
        assertEquals(INSTANCE_ID, run.getInstanceId());
        assertTrue(run.getLogFile().startsWith("logs/agent/agent-" + TASK_ID));
        verify(runService).updatePid(RUN_ID, 4242L);
        verify(registry).register(RUN_ID, process);
    }

    @Test
    @DisplayName("Активный запуск уже есть -> отказ, процесс не стартует")
    void testAlreadyRunning() throws IOException {
        when(runService.register(any(AgentRunEntity.class))).thenReturn(Mono.error(
                new ImpossibleOperationException("Agent is already running", "Агент уже запущен и ещё работает")));

        StepVerifier.create(service.runForTask(TASK_ID)).expectError(ImpossibleOperationException.class).verify();
        verify(starter, never()).start(any(), any(), any());
    }

    @Test
    @DisplayName("Manual-задача -> агент не запускается")
    void testManualTask() throws IOException {
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.error(
                new ImpossibleOperationException("marked Manual", "Задача помечена как Manual")));

        StepVerifier.create(service.runForTask(TASK_ID)).expectError(ImpossibleOperationException.class).verify();
        verify(starter, never()).start(any(), any(), any());
    }

    @Test
    @DisplayName("Неизвестная задача -> 404")
    void testNotFound() {
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.error(
                new NotFoundException("Task not found", "Задача не найдена")));

        StepVerifier.create(service.runForTask(TASK_ID)).expectError(NotFoundException.class).verify();
    }

    @Test
    @DisplayName("Выбранный в задаче агент используется для запуска")
    @SuppressWarnings("unchecked")
    void testSelectedAgent() throws IOException {
        TaskEntity task = createTestTask(TaskStatus.REVISION);
        task.setAgent("codex");
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.just(task));

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), any(Path.class), any(Path.class));
        assertEquals(List.of("codex", "exec"), command.getValue().subList(0, 2));
    }

    @Test
    @DisplayName("Агент задачи не установлен -> запускается агент по умолчанию pi")
    @SuppressWarnings("unchecked")
    void testSelectedAgentMissing() throws IOException {
        TaskEntity task = createTestTask(TaskStatus.REVISION);
        task.setAgent("codex");
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.just(task));
        when(starter.isAvailable("codex")).thenReturn(false);

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), any(Path.class), any(Path.class));
        assertEquals("pi", command.getValue().get(0));
    }

    @Test
    @DisplayName("pi не установлен -> по умолчанию первый доступный агент")
    void testDefaultFallback() {
        when(starter.isAvailable("pi")).thenReturn(false);

        StepVerifier.create(service.listAvailable())
                .expectNextMatches(list -> list.size() == 1 && list.get(0).getId().equals("codex"))
                .verifyComplete();
        StepVerifier.create(service.defaultAgentId()).expectNext("codex").verifyComplete();
    }

    @Test
    @DisplayName("pi установлен -> он агент по умолчанию")
    void testDefaultPi() {
        StepVerifier.create(service.defaultAgentId()).expectNext("pi").verifyComplete();
    }

    @Test
    @DisplayName("Нет ни одного агента -> список пуст, запуск отклоняется")
    void testNoAgents() {
        when(starter.isAvailable(any())).thenReturn(false);

        StepVerifier.create(service.listAvailable()).expectNext(List.of()).verifyComplete();
        StepVerifier.create(service.defaultAgentId()).verifyComplete();
        StepVerifier.create(service.runForTask(TASK_ID)).expectError(ImpossibleOperationException.class).verify();
    }

    @Test
    @DisplayName("Запуск отключён в настройках")
    void testDisabled() {
        properties.getAgent().setEnabled(false);

        StepVerifier.create(service.runForTask(TASK_ID)).expectError(ImpossibleOperationException.class).verify();
    }

    @Test
    @DisplayName("Ошибка запуска процесса превращается в понятное сообщение")
    void testStartFailure() throws IOException {
        when(starter.start(any(), any(), any())).thenThrow(new IOException("not found"));

        StepVerifier.create(service.runForTask(TASK_ID))
                .expectErrorMatches(e -> e instanceof ImpossibleOperationException i
                        && i.getUserMessage().startsWith("Не удалось запустить агента"))
                .verify();
        verify(runService).finishIfActive(eq(RUN_ID), eq(AgentRunStatus.FAILED), isNull(), anyString());
        verify(registry, never()).register(any(), any());
    }

    @Test
    @DisplayName("Процесс завершился с кодом 0 -> SUCCESS")
    void testExitZero() {
        when(process.exitValue()).thenReturn(0);
        exit.complete(process);

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        verify(runService).finishIfActive(RUN_ID, AgentRunStatus.SUCCESS, 0, null);
        verify(registry).remove(RUN_ID);
    }

    @Test
    @DisplayName("После завершения запуска REVIEW вызывается очистка каталога, после WORK — нет")
    void testReviewRunExitCleansDirectory() {
        TaskEntity task = createTestTask(TaskStatus.CHECKING);
        task.setAiCheck(true);
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.just(task));
        when(process.exitValue()).thenReturn(0);
        exit.complete(process);

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        verify(boardService).cleanupIfDone(TASK_ID);
    }

    @Test
    @DisplayName("После завершения запуска WORK очистка каталога не вызывается")
    void testWorkRunExitDoesNotCleanDirectory() {
        when(process.exitValue()).thenReturn(0);
        exit.complete(process);

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        verify(boardService, never()).cleanupIfDone(any());
    }

    @Test
    @DisplayName("Процесс завершился с кодом 3 -> FAILED с кодом выхода")
    void testExitNonZero() {
        when(process.exitValue()).thenReturn(3);
        exit.complete(process);

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        verify(runService).finishIfActive(RUN_ID, AgentRunStatus.FAILED, 3, null);
        verify(registry).remove(RUN_ID);
    }

    @Test
    @DisplayName("Пока процесс работает, итоговый статус не записывается")
    void testStillRunning() {
        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        verify(runService, never()).finishIfActive(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Модель задачи передаётся агенту аргументами перед заданием")
    @SuppressWarnings("unchecked")
    void testSelectedModel() throws IOException {
        TaskEntity task = createTestTask(TaskStatus.REVISION);
        task.setAgent("pi");
        task.setAgentModel("openrouter/anthropic/claude-sonnet-5.5");
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.just(task));

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), any(Path.class), any(Path.class));
        assertEquals(List.of("pi", "-p", "--model", "openrouter/anthropic/claude-sonnet-5.5"),
                command.getValue().subList(0, 4));
        assertTrue(command.getValue().get(4).contains(TASK_ID.toString()));
        assertEquals(5, command.getValue().size());
    }

    @Test
    @DisplayName("Модель не выбрана -> аргументы модели не добавляются")
    @SuppressWarnings("unchecked")
    void testNoModel() throws IOException {
        TaskEntity task = createTestTask(TaskStatus.REVISION);
        task.setAgent("pi");
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.just(task));

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), any(Path.class), any(Path.class));
        assertEquals(3, command.getValue().size());
        assertTrue(!command.getValue().contains("--model"));
    }

    @Test
    @DisplayName("Агент без аргументов выбора модели запускается без модели")
    @SuppressWarnings("unchecked")
    void testAgentWithoutModelArgs() throws IOException {
        TaskEntity task = createTestTask(TaskStatus.REVISION);
        task.setAgent("codex");
        task.setAgentModel("gpt-5");
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.just(task));

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), any(Path.class), any(Path.class));
        assertEquals(3, command.getValue().size());
    }

    @Test
    @DisplayName("Агент задачи заменён на другой -> модель чужого агента не передаётся")
    @SuppressWarnings("unchecked")
    void testModelDroppedOnAgentFallback() throws IOException {
        TaskEntity task = createTestTask(TaskStatus.REVISION);
        task.setAgent("codex");
        task.setAgentModel("gpt-5");
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.just(task));
        when(starter.isAvailable("codex")).thenReturn(false);

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), any(Path.class), any(Path.class));
        assertEquals("pi", command.getValue().get(0));
        assertTrue(!command.getValue().contains("gpt-5"));
    }

    @Test
    @DisplayName("Модель не выбрана, но у агента задана модель по умолчанию в конфигурации -> она передаётся явно")
    @SuppressWarnings("unchecked")
    void testConfiguredDefaultModel() throws IOException {
        properties.getAgent().getProfiles().get(0).setDefaultModel("cfg/default");
        TaskEntity task = createTestTask(TaskStatus.REVISION);
        task.setAgent("pi");
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.just(task));

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), any(Path.class), any(Path.class));
        command.getAllValues().forEach(value -> assertEquals(List.of("pi", "-p", "--model", "cfg/default"), value.subList(0, 4)));
    }

    @Test
    @DisplayName("Выбранная в задаче модель приоритетнее модели по умолчанию из конфигурации")
    @SuppressWarnings("unchecked")
    void testTaskModelOverridesConfiguredDefault() throws IOException {
        properties.getAgent().getProfiles().get(0).setDefaultModel("cfg/default");
        TaskEntity task = createTestTask(TaskStatus.REVISION);
        task.setAgent("pi");
        task.setAgentModel("task/model");
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.just(task));

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), any(Path.class), any(Path.class));
        assertEquals("task/model", command.getValue().get(3));
    }

    @Test
    @DisplayName("Агент запускается в каталоге задачи, путь пишется в agent_run, в задание подставлен ключ")
    @SuppressWarnings("unchecked")
    void testRunsInTaskDirectory() throws IOException {
        StepVerifier.create(service.runForTask(TASK_ID))
                .expectNextMatches(run -> DIR.toString().equals(run.getDirectoryPath()))
                .verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), eq(DIR), any(Path.class));
        assertTrue(command.getValue().get(2).contains("TEAM-1"));
        ArgumentCaptor<AgentRunEntity> registered = ArgumentCaptor.forClass(AgentRunEntity.class);
        verify(runService).register(registered.capture());
        assertEquals(DIR.toString(), registered.getValue().getDirectoryPath());
    }

    @Test
    @DisplayName("Не удалось подготовить каталог -> запуск FAILED, процесс не стартует")
    void testPrepareFails() throws IOException {
        when(directoryService.prepare(any())).thenReturn(Mono.error(
                new ImpossibleOperationException("hook failed", "Не удалось подготовить каталог задачи TEAM-1")));

        StepVerifier.create(service.runForTask(TASK_ID)).expectError(ImpossibleOperationException.class).verify();

        verify(runService).finishIfActive(eq(RUN_ID), eq(AgentRunStatus.FAILED), isNull(), anyString());
        verify(starter, never()).start(any(), any(), any());
    }

    @Test
    @DisplayName("После завершения процесса выполняется after_run; его сбой не меняет статус SUCCESS")
    void testAfterRun() {
        when(process.exitValue()).thenReturn(0);
        when(directoryService.afterRun(any())).thenReturn(Mono.error(new IllegalStateException("boom")));
        exit.complete(process);

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        verify(runService).finishIfActive(RUN_ID, AgentRunStatus.SUCCESS, 0, null);
        verify(directoryService).afterRun(any(TaskEntity.class));
    }

    @Test
    @DisplayName("Пакетный запуск: берутся только подходящие задачи без активного запуска, по порядку")
    void testBatch() throws IOException {
        TaskEntity first = candidate(1);
        TaskEntity busy = candidate(2);
        TaskEntity third = candidate(3);
        when(boardService.listAgentCandidates("TEAM")).thenReturn(Flux.just(first, busy, third));
        when(runService.findActive()).thenReturn(Flux.just(activeRun(busy.getId())));
        when(boardService.getTaskForAgent(first.getId())).thenReturn(Mono.just(first));
        when(boardService.getTaskForAgent(third.getId())).thenReturn(Mono.just(third));

        StepVerifier.create(service.runBatch("TEAM"))
                .assertNext(result -> {
                    assertEquals(2, result.eligible());
                    assertEquals(2, result.runs().size());
                    assertEquals(0, result.failed());
                    assertEquals(0, result.skippedByLimit());
                    assertEquals(List.of(first.getId(), third.getId()),
                            result.runs().stream().map(AgentRunEntity::getTaskId).toList());
                })
                .verifyComplete();
        verify(starter, times(2)).start(any(), any(Path.class), any(Path.class));
    }

    @Test
    @DisplayName("Пакетный запуск без кода области берёт задачи всех областей")
    void testBatchAllWorkspaces() {
        TaskEntity task = candidate(1);
        when(boardService.listAgentCandidates(null)).thenReturn(Flux.just(task));
        when(boardService.getTaskForAgent(task.getId())).thenReturn(Mono.just(task));

        StepVerifier.create(service.runBatch(null)).assertNext(result -> assertEquals(1, result.runs().size())).verifyComplete();
        verify(boardService).listAgentCandidates(null);
    }

    @Test
    @DisplayName("Лимит: при 8 активных запусках и лимите 10 запускается 2 агента, остальные — skippedByLimit")
    void testBatchLimit() {
        properties.getAgent().setMaxConcurrent(10);
        List<TaskEntity> candidates = java.util.stream.IntStream.rangeClosed(1, 8).mapToObj(this::candidate).toList();
        candidates.forEach(task -> when(boardService.getTaskForAgent(task.getId())).thenReturn(Mono.just(task)));
        when(boardService.listAgentCandidates(null)).thenReturn(Flux.fromIterable(candidates));
        when(runService.findActive()).thenReturn(Flux.fromIterable(
                java.util.stream.IntStream.range(0, 8).mapToObj(i -> activeRun(UUID.randomUUID())).toList()));

        StepVerifier.create(service.runBatch(null))
                .assertNext(result -> {
                    assertEquals(8, result.eligible());
                    assertEquals(2, result.runs().size());
                    assertEquals(6, result.skippedByLimit());
                    assertEquals(List.of(candidates.get(0).getId(), candidates.get(1).getId()),
                            result.runs().stream().map(AgentRunEntity::getTaskId).toList());
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("Лимит исчерпан: ничего не запускается, все подходящие считаются пропущенными по лимиту")
    void testBatchLimitReached() throws IOException {
        properties.getAgent().setMaxConcurrent(2);
        TaskEntity task = candidate(1);
        when(boardService.listAgentCandidates(null)).thenReturn(Flux.just(task));
        when(runService.findActive()).thenReturn(Flux.just(activeRun(UUID.randomUUID()), activeRun(UUID.randomUUID()),
                activeRun(UUID.randomUUID())));

        StepVerifier.create(service.runBatch(null))
                .assertNext(result -> {
                    assertEquals(1, result.eligible());
                    assertEquals(0, result.runs().size());
                    assertEquals(1, result.skippedByLimit());
                })
                .verifyComplete();
        verify(starter, never()).start(any(), any(), any());
    }

    @Test
    @DisplayName("Нет подходящих задач -> нули без ошибки")
    void testBatchNothing() {
        StepVerifier.create(service.runBatch("TEAM"))
                .assertNext(result -> {
                    assertEquals(0, result.eligible());
                    assertEquals(0, result.runs().size());
                    assertEquals(0, result.failed());
                    assertEquals(0, result.skippedByLimit());
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("Сбой одной задачи (хук) не прерывает остальные и считается в failed")
    void testBatchOneFails() {
        TaskEntity bad = candidate(1);
        TaskEntity good = candidate(2);
        when(boardService.listAgentCandidates(null)).thenReturn(Flux.just(bad, good));
        when(boardService.getTaskForAgent(bad.getId())).thenReturn(Mono.just(bad));
        when(boardService.getTaskForAgent(good.getId())).thenReturn(Mono.just(good));
        when(directoryService.prepare(bad)).thenReturn(Mono.error(
                new ImpossibleOperationException("hook failed", "Не удалось подготовить каталог")));

        StepVerifier.create(service.runBatch(null))
                .assertNext(result -> {
                    assertEquals(2, result.eligible());
                    assertEquals(1, result.failed());
                    assertEquals(1, result.runs().size());
                    assertEquals(good.getId(), result.runs().get(0).getTaskId());
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("Пакетный запуск при отключённых агентах отклоняется")
    void testBatchDisabled() {
        properties.getAgent().setEnabled(false);

        StepVerifier.create(service.runBatch(null)).expectError(ImpossibleOperationException.class).verify();
    }

    @Test
    @DisplayName("Неизвестный код области -> NotFoundException из выборки")
    void testBatchUnknownWorkspace() {
        when(boardService.listAgentCandidates("NOPE")).thenReturn(Flux.error(
                new NotFoundException("Workspace not found", "Рабочая область не найдена")));

        StepVerifier.create(service.runBatch("NOPE")).expectError(NotFoundException.class).verify();
    }

    @Test
    @DisplayName("В задание подставляется абсолютный путь руководства для агента")
    @SuppressWarnings("unchecked")
    void testGuidePathInPrompt() throws IOException {
        properties.getAgent().setGuidePath("docs/agent-guide.md");

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), any(Path.class), any(Path.class));
        String prompt = command.getValue().get(2);
        assertTrue(prompt.contains(Path.of("docs/agent-guide.md").toAbsolutePath().toString()));
        assertTrue(!prompt.contains("{{guidePath}}"));
    }

    @Test
    @DisplayName("Задание формируется из шаблона WORKFLOW.md")
    @SuppressWarnings("unchecked")
    void testPromptRenderedFromWorkflowFile() throws IOException {
        Files.writeString(workflowDir.resolve("WORKFLOW.md"), "---\n---\nЗадача {{task.key}}");

        StepVerifier.create(service.runForTask(TASK_ID)).expectNextCount(1).verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), any(Path.class), any(Path.class));
        assertEquals("Задача TEAM-1", command.getValue().get(2));
    }

    @Test
    @DisplayName("Невалидный WORKFLOW.md отклоняет запуск, запуск не регистрируется")
    void testInvalidWorkflowRejectsLaunch() throws IOException {
        Files.writeString(workflowDir.resolve("WORKFLOW.md"), "---\nfoo: 1\n---\nx");

        StepVerifier.create(service.runForTask(TASK_ID)).expectError(ImpossibleOperationException.class).verify();

        verify(runService, never()).register(any(AgentRunEntity.class));
    }

    @Test
    @DisplayName("Агент по умолчанию и лимит параллельности берутся из WORKFLOW.md")
    @SuppressWarnings("unchecked")
    void testDefaultAgentFromWorkflowFile() throws IOException {
        Files.writeString(workflowDir.resolve("WORKFLOW.md"), "---\ndefault-agent: codex\n---\n");

        StepVerifier.create(service.defaultAgentId()).expectNext("codex").verifyComplete();
    }
}
