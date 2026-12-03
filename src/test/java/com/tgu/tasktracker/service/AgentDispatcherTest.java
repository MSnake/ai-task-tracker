package com.tgu.tasktracker.service;

import static com.tgu.tasktracker.TestHelper.createTestRun;
import static com.tgu.tasktracker.TestHelper.createTestTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunKind;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;
import com.tgu.tasktracker.service.entity.TaskCommentEntityService;
import com.tgu.tasktracker.service.entity.AgentRunEntityService.LastRun;
import com.tgu.tasktracker.service.workflow.RetryPolicy;
import com.tgu.tasktracker.service.workflow.WorkflowService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InOrder;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("Класс AgentDispatcher")
class AgentDispatcherTest {

    private final AppProperties properties = new AppProperties();
    private final TaskBoardService boardService = mock(TaskBoardService.class);
    private final AgentRunEntityService runService = mock(AgentRunEntityService.class);
    private final AgentLaunchService launchService = mock(AgentLaunchService.class);
    private final AgentRunService agentRunService = mock(AgentRunService.class);
    private final TaskCommentEntityService commentService = mock(TaskCommentEntityService.class);
    private AgentDispatcher dispatcher;

    @TempDir
    Path dir;

    @BeforeEach
    void setUp() {
        properties.getAgent().setWorkflowFile(dir.resolve("WORKFLOW.md").toString());
        properties.getAgent().setMaxConcurrent(3);
        properties.getAgent().getDispatcher().setEnabled(true);
        dispatcher = new AgentDispatcher(properties, new WorkflowService(properties), boardService, runService,
                launchService, agentRunService, commentService);
        when(commentService.countRejectedSinceHuman()).thenReturn(Mono.just(Map.of()));
        when(agentRunService.reconcile()).thenReturn(Mono.just(0));
        when(runService.findActive()).thenReturn(Flux.empty());
        when(runService.lastRunByTask()).thenReturn(Mono.just(Map.of()));
        when(boardService.listDispatchCandidates(any(), any(), any(), anyInt(), any(), any())).thenReturn(Flux.empty());
        when(launchService.runForTask(any(), anyInt())).thenAnswer(inv -> Mono.just(createTestRun(AgentRunStatus.RUNNING, true)));
    }

    private static TaskEntity task() {
        TaskEntity task = createTestTask(TaskStatus.BACKLOG);
        task.setId(UUID.randomUUID());
        return task;
    }

    private static AgentRunEntity activeRun(UUID taskId) {
        AgentRunEntity run = createTestRun(AgentRunStatus.RUNNING, true);
        run.setTaskId(taskId);
        return run;
    }

    @Nested
    @DisplayName("Выключенный диспетчер")
    class Disabled {

        @Test
        @DisplayName("Не обращается ни к БД, ни к запуску агентов")
        void testDisabledDoesNothing() {
            properties.getAgent().getDispatcher().setEnabled(false);

            StepVerifier.create(dispatcher.dispatch()).expectNext(0).verifyComplete();

            verifyNoInteractions(boardService, runService, launchService, agentRunService);
        }
    }

    @Nested
    @DisplayName("Запуск кандидатов")
    class Launch {

        @Test
        @DisplayName("Запускает не больше свободных слотов, в порядке кандидатов")
        void testLaunchesUpToFreeSlots() {
            List<TaskEntity> candidates = List.of(task(), task(), task(), task(), task());
            when(runService.findActive()).thenReturn(Flux.just(activeRun(UUID.randomUUID())));
            when(boardService.listDispatchCandidates(any(), any(), any(), anyInt(), any(), any())).thenReturn(Flux.fromIterable(candidates).map(task -> new DispatchCandidate(task, 1)));

            StepVerifier.create(dispatcher.dispatch()).expectNext(2).verifyComplete();

            verify(launchService).runForTask(candidates.get(0).getId(), 1);
            verify(launchService).runForTask(candidates.get(1).getId(), 1);
            verify(launchService, times(2)).runForTask(any(), anyInt());
        }

        @Test
        @DisplayName("Не запускает задачу, у которой уже есть активный запуск")
        void testSkipsBusyTasks() {
            TaskEntity busy = task();
            TaskEntity free = task();
            when(runService.findActive()).thenReturn(Flux.just(activeRun(busy.getId())));
            when(boardService.listDispatchCandidates(any(), any(), any(), anyInt(), any(), any())).thenReturn(Flux.just(new DispatchCandidate(busy, 1), new DispatchCandidate(free, 1)));

            StepVerifier.create(dispatcher.dispatch()).expectNext(1).verifyComplete();

            verify(launchService, never()).runForTask(eq(busy.getId()), anyInt());
            verify(launchService).runForTask(free.getId(), 1);
        }

        @Test
        @DisplayName("Нет свободных слотов — запусков нет")
        void testNoFreeSlots() {
            when(runService.findActive()).thenReturn(Flux.just(activeRun(UUID.randomUUID()),
                    activeRun(UUID.randomUUID()), activeRun(UUID.randomUUID())));
            when(boardService.listDispatchCandidates(any(), any(), any(), anyInt(), any(), any())).thenReturn(Flux.just(new DispatchCandidate(task(), 1)));

            StepVerifier.create(dispatcher.dispatch()).expectNext(0).verifyComplete();

            verifyNoInteractions(launchService);
        }

        @Test
        @DisplayName("Передаёт активные статусы из WORKFLOW.md и времена последних запусков")
        void testPassesWorkflowStatusesAndLastRuns() throws IOException {
            Files.writeString(dir.resolve("WORKFLOW.md"), "---\nactive-statuses: [ANALYSE]\n---\n", StandardCharsets.UTF_8);
            Map<UUID, LastRun> lastRuns = Map.of(UUID.randomUUID(),
                    new LastRun(Instant.parse("2026-11-29T10:00:00Z"), AgentRunStatus.FAILED, 1, AgentRunKind.WORK));
            when(runService.lastRunByTask()).thenReturn(Mono.just(lastRuns));

            StepVerifier.create(dispatcher.dispatch()).expectNext(0).verifyComplete();

            verify(boardService).listDispatchCandidates(eq(EnumSet.of(TaskStatus.ANALYSE)), eq(lastRuns), eq(Map.of()), eq(10),
                    eq(new RetryPolicy(3, Duration.ofMinutes(1), Duration.ofMinutes(10))), any(Instant.class));
        }

        @Test
        @DisplayName("Передаёт число отказов AI-Reviewer по задачам и лимит кругов из WORKFLOW.md")
        void testPassesRejectedRoundsAndMaxRounds() throws IOException {
            Files.writeString(dir.resolve("WORKFLOW.md"), "---\nreview:\n  max-rounds: 4\n---\n", StandardCharsets.UTF_8);
            UUID taskId = UUID.randomUUID();
            when(commentService.countRejectedSinceHuman()).thenReturn(Mono.just(Map.of(taskId, 3L)));

            StepVerifier.create(dispatcher.dispatch()).expectNext(0).verifyComplete();

            verify(boardService).listDispatchCandidates(any(), any(), eq(Map.of(taskId, 3L)), eq(4), any(), any(Instant.class));
        }

        @Test
        @DisplayName("Сбой одного запуска (в том числе гонка экземпляров) не мешает остальным")
        void testOneFailureDoesNotStopOthers() {
            TaskEntity first = task();
            TaskEntity second = task();
            when(boardService.listDispatchCandidates(any(), any(), any(), anyInt(), any(), any())).thenReturn(Flux.just(new DispatchCandidate(first, 1), new DispatchCandidate(second, 1)));
            when(launchService.runForTask(first.getId(), 1)).thenReturn(Mono.error(
                    new ImpossibleOperationException("Agent is already running", "Агент уже запущен")));

            StepVerifier.create(dispatcher.dispatch()).expectNext(1).verifyComplete();

            verify(launchService).runForTask(second.getId(), 1);
        }
    }

    @Nested
    @DisplayName("Повторы")
    class Retries {

        @Test
        @DisplayName("Повтор запускается со своим номером попытки")
        void testLaunchesRetryWithAttempt() {
            TaskEntity retry = task();
            when(boardService.listDispatchCandidates(any(), any(), any(), anyInt(), any(), any()))
                    .thenReturn(Flux.just(new DispatchCandidate(retry, 2)));

            StepVerifier.create(dispatcher.dispatch()).expectNext(1).verifyComplete();

            verify(launchService).runForTask(retry.getId(), 2);
        }

        @Test
        @DisplayName("Политика повтора берётся из WORKFLOW.md")
        void testPassesRetryFromWorkflow() throws IOException {
            Files.writeString(dir.resolve("WORKFLOW.md"),
                    "---\nretry: {max-attempts: 5, backoff: PT30S, max-backoff: PT5M}\n---\n", StandardCharsets.UTF_8);

            StepVerifier.create(dispatcher.dispatch()).expectNext(0).verifyComplete();

            verify(boardService).listDispatchCandidates(any(), any(), any(), anyInt(),
                    eq(new RetryPolicy(5, Duration.ofSeconds(30), Duration.ofMinutes(5))), any(Instant.class));
        }
    }

    @Nested
    @DisplayName("Reconcile")
    class Reconcile {

        @Test
        @DisplayName("Выполняется до выбора кандидатов")
        void testReconcileRunsBeforeLaunch() {
            when(agentRunService.reconcile()).thenReturn(Mono.just(1));

            StepVerifier.create(dispatcher.dispatch()).expectNext(0).verifyComplete();

            InOrder order = inOrder(agentRunService, boardService);
            order.verify(agentRunService).reconcile();
            order.verify(boardService).listDispatchCandidates(any(), any(), any(), anyInt(), any(), any());
        }

        @Test
        @DisplayName("Сбой reconcile не мешает запуску новых агентов")
        void testReconcileFailureDoesNotBlockLaunch() {
            TaskEntity candidate = task();
            when(agentRunService.reconcile()).thenReturn(Mono.error(new IllegalStateException("db")));
            when(boardService.listDispatchCandidates(any(), any(), any(), anyInt(), any(), any()))
                    .thenReturn(Flux.just(new DispatchCandidate(candidate, 1)));

            StepVerifier.create(dispatcher.dispatch()).expectNext(1).verifyComplete();

            verify(launchService).runForTask(candidate.getId(), 1);
        }

        @Test
        @DisplayName("Выполняется, даже когда свободных слотов нет")
        void testReconcileRunsWithoutFreeSlots() {
            when(runService.findActive()).thenReturn(Flux.just(activeRun(UUID.randomUUID()),
                    activeRun(UUID.randomUUID()), activeRun(UUID.randomUUID())));

            StepVerifier.create(dispatcher.dispatch()).expectNext(0).verifyComplete();

            verify(agentRunService).reconcile();
        }

        @Test
        @DisplayName("Выключенный диспетчер и невалидный WORKFLOW.md не вызывают reconcile")
        void testDisabledOrInvalidWorkflowSkipsReconcile() throws IOException {
            properties.getAgent().getDispatcher().setEnabled(false);
            StepVerifier.create(dispatcher.dispatch()).expectNext(0).verifyComplete();

            properties.getAgent().getDispatcher().setEnabled(true);
            Files.writeString(dir.resolve("WORKFLOW.md"), "---\nunknown-key: 1\n---\n", StandardCharsets.UTF_8);
            StepVerifier.create(dispatcher.dispatch()).expectNext(0).verifyComplete();

            verifyNoInteractions(agentRunService);
        }
    }

    @Nested
    @DisplayName("Ошибки")
    class Errors {

        @Test
        @DisplayName("Невалидный WORKFLOW.md без рабочей версии — тик пропускается без ошибки")
        void testInvalidWorkflowSkipsTick() throws IOException {
            Files.writeString(dir.resolve("WORKFLOW.md"), "---\nunknown-key: 1\n---\n", StandardCharsets.UTF_8);

            StepVerifier.create(dispatcher.dispatch()).expectNext(0).verifyComplete();

            verifyNoInteractions(boardService, launchService);
        }

        @Test
        @DisplayName("Ошибка БД возвращается из dispatch, но не вылетает из tick")
        void testRepositoryErrorPropagatesFromDispatchButNotTick() {
            when(runService.findActive()).thenReturn(Flux.error(new IllegalStateException("db down")));

            StepVerifier.create(dispatcher.dispatch()).expectError(IllegalStateException.class).verify();
            dispatcher.tick();
        }

        @Test
        @DisplayName("Пока предыдущий тик не завершён, новый пропускается")
        void testSkipsTickWhilePreviousRunning() {
            TaskEntity candidate = task();
            when(boardService.listDispatchCandidates(any(), any(), any(), anyInt(), any(), any())).thenReturn(Flux.just(new DispatchCandidate(candidate, 1)));
            when(launchService.runForTask(any(), anyInt())).thenReturn(Mono.never());

            dispatcher.tick();
            dispatcher.tick();

            verify(launchService, times(1)).runForTask(candidate.getId(), 1);
        }
    }

    @Nested
    @DisplayName("Состояние")
    class Status {

        @Test
        @DisplayName("Показывает флаг, интервал и время последнего тика")
        void testStatusReportsLastTick() {
            properties.getAgent().getDispatcher().setInterval(Duration.ofSeconds(45));
            AgentDispatcher.Status before = dispatcher.status();
            assertTrue(before.enabled());
            assertEquals(Duration.ofSeconds(45), before.interval());
            assertNull(before.lastTickAt());

            dispatcher.tick();

            assertNotNull(dispatcher.status().lastTickAt());
            properties.getAgent().getDispatcher().setEnabled(false);
            assertFalse(dispatcher.status().enabled());
        }
    }
}
