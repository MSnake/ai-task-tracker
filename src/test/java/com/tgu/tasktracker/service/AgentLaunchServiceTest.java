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
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("Класс AgentLaunchService")
class AgentLaunchServiceTest {

    private final AppProperties properties = new AppProperties();
    private final TaskBoardService boardService = mock(TaskBoardService.class);
    private final AgentProcessStarter starter = mock(AgentProcessStarter.class);
    private final AgentRunEntityService runService = mock(AgentRunEntityService.class);
    private final AgentProcessRegistry registry = mock(AgentProcessRegistry.class);
    private final Process process = mock(Process.class);
    private final CompletableFuture<Process> exit = new CompletableFuture<>();
    private AgentLaunchService service;

    @BeforeEach
    void setUp() throws IOException {
        AppProperties.Profile pi = new AppProperties.Profile("pi", "pi", List.of("pi", "-p", "{prompt}"));
        pi.setModelArgs(List.of("--model", "{model}"));
        AppProperties.Profile codex = new AppProperties.Profile("codex", "Codex", List.of("codex", "exec", "{prompt}"));
        properties.getAgent().setProfiles(List.of(pi, codex));
        when(starter.isAvailable(any())).thenReturn(true);
        properties.setInstanceId(INSTANCE_ID);
        service = new AgentLaunchService(properties, boardService, starter, runService, registry);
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
        assertEquals(INSTANCE_ID, run.getInstanceId());
        assertTrue(run.getLogFile().startsWith("logs/agent/agent-" + TASK_ID));
        verify(runService).updatePid(RUN_ID, 4242L);
        verify(registry).register(RUN_ID, process);
    }

    @Test
    @DisplayName("Запуск для всех задач без идентификатора задачи")
    void testRunForAll() {
        StepVerifier.create(service.runForAll())
                .expectNextMatches(run -> run.getTaskId() == null && run.getPid() == 4242L)
                .verifyComplete();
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
        StepVerifier.create(service.runForAll()).expectError(ImpossibleOperationException.class).verify();
    }

    @Test
    @DisplayName("Запуск отключён в настройках")
    void testDisabled() {
        properties.getAgent().setEnabled(false);

        StepVerifier.create(service.runForAll()).expectError(ImpossibleOperationException.class).verify();
    }

    @Test
    @DisplayName("Ошибка запуска процесса превращается в понятное сообщение")
    void testStartFailure() throws IOException {
        when(starter.start(any(), any(), any())).thenThrow(new IOException("not found"));

        StepVerifier.create(service.runForAll())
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
    @DisplayName("Процесс завершился с кодом 3 -> FAILED с кодом выхода")
    void testExitNonZero() {
        when(process.exitValue()).thenReturn(3);
        exit.complete(process);

        StepVerifier.create(service.runForAll()).expectNextCount(1).verifyComplete();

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
    @DisplayName("Запуск для всех задач идёт без выбора модели")
    @SuppressWarnings("unchecked")
    void testRunForAllWithoutModel() throws IOException {
        StepVerifier.create(service.runForAll()).expectNextCount(1).verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter).start(command.capture(), any(Path.class), any(Path.class));
        assertTrue(!command.getValue().contains("--model"));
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
        StepVerifier.create(service.runForAll()).expectNextCount(1).verifyComplete();

        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(starter, times(2)).start(command.capture(), any(Path.class), any(Path.class));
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
}
