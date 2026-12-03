package com.tgu.tasktracker.service;

import static com.tgu.tasktracker.TestHelper.INSTANCE_ID;
import static com.tgu.tasktracker.TestHelper.RUN_ID;
import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static com.tgu.tasktracker.TestHelper.createTestRun;
import static com.tgu.tasktracker.TestHelper.createTestTask;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunKind;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;
import com.tgu.tasktracker.service.entity.TaskEntityService;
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

@DisplayName("Класс AgentRunService")
class AgentRunServiceTest {

    private final AgentRunEntityService runService = mock(AgentRunEntityService.class);
    private final AgentProcessRegistry registry = mock(AgentProcessRegistry.class);
    private final TaskEntityService taskService = mock(TaskEntityService.class);
    private final AppProperties properties = new AppProperties();
    private AgentRunService service;

    @TempDir
    Path dir;

    @BeforeEach
    void setUp() {
        properties.setInstanceId(INSTANCE_ID);
        properties.getAgent().setWorkflowFile(dir.resolve("WORKFLOW.md").toString());
        service = new AgentRunService(runService, registry, taskService, properties, new WorkflowService(properties));
        when(taskService.findAllLight(null)).thenReturn(Flux.just(createTestTask(TaskStatus.IN_PROGRESS)));
    }

    private AgentRunEntity active() {
        return createTestRun(AgentRunStatus.RUNNING, true);
    }

    private AgentRunEntity stopped() {
        return createTestRun(AgentRunStatus.STOPPED, false);
    }

    @Test
    @DisplayName("Список подставляет название задачи; у запуска по всем задачам названия нет")
    void testListFillsTaskTitle() {
        AgentRunEntity all = createTestRun(AgentRunStatus.RUNNING, true);
        all.setTaskId(null);
        when(runService.search(null, null, true)).thenReturn(Flux.just(active(), all));

        StepVerifier.create(service.list(null, null, true))
                .expectNextMatches(view -> view.run().getTaskId().equals(TASK_ID)
                        && "Подготовить отчёт".equals(view.taskTitle()) && "TEAM-1".equals(view.taskKey()))
                .expectNextMatches(view -> view.run().getTaskId() == null && view.taskTitle() == null && view.taskKey() == null)
                .verifyComplete();
    }

    @Test
    @DisplayName("Список отдаёт лимит попыток из WORKFLOW.md")
    void testListContainsMaxAttempts() throws IOException {
        Files.writeString(dir.resolve("WORKFLOW.md"), "---\nretry: {max-attempts: 5}\n---\n", StandardCharsets.UTF_8);
        when(runService.search(null, null, true)).thenReturn(Flux.just(active()));

        StepVerifier.create(service.list(null, null, true))
                .expectNextMatches(view -> view.maxAttempts() == 5)
                .verifyComplete();
    }

    @Test
    @DisplayName("Без рабочего WORKFLOW.md лимит попыток берётся из app.agent.retry")
    void testMaxAttemptsFallsBackToProperties() throws IOException {
        Files.writeString(dir.resolve("WORKFLOW.md"), "---\nunknown-key: 1\n---\n", StandardCharsets.UTF_8);
        properties.getAgent().getRetry().setMaxAttempts(7);
        when(runService.search(null, null, true)).thenReturn(Flux.just(active()));

        StepVerifier.create(service.list(null, null, true))
                .expectNextMatches(view -> view.maxAttempts() == 7)
                .verifyComplete();
    }

    @Test
    @DisplayName("Остановка локального процесса: сначала запись STOPPED в БД, затем завершение процесса")
    void testStopLocal() {
        when(runService.getById(RUN_ID)).thenReturn(Mono.just(active()), Mono.just(stopped()));
        when(registry.find(RUN_ID)).thenReturn(Optional.of(mock(Process.class)));
        when(runService.finishIfActive(RUN_ID, AgentRunStatus.STOPPED, null, null)).thenReturn(Mono.just(true));
        when(registry.destroy(RUN_ID)).thenReturn(true);

        StepVerifier.create(service.stop(RUN_ID))
                .expectNextMatches(view -> view.run().getStatus() == AgentRunStatus.STOPPED)
                .verifyComplete();

        InOrder order = inOrder(runService, registry);
        order.verify(runService).finishIfActive(RUN_ID, AgentRunStatus.STOPPED, null, null);
        order.verify(registry).destroy(RUN_ID);
        verify(runService, never()).requestStop(any());
    }

    @Test
    @DisplayName("Процесса нет, но запуск этого экземпляра (после перезапуска): помечается STOPPED без завершения процесса")
    void testStopOrphanOwnInstance() {
        when(runService.getById(RUN_ID)).thenReturn(Mono.just(active()), Mono.just(stopped()));
        when(registry.find(RUN_ID)).thenReturn(Optional.empty());
        when(runService.finishIfActive(RUN_ID, AgentRunStatus.STOPPED, null,
                "Процесс агента недоступен после перезапуска сервера")).thenReturn(Mono.just(true));

        StepVerifier.create(service.stop(RUN_ID)).expectNextCount(1).verifyComplete();

        verify(registry, never()).destroy(any());
        verify(runService, never()).requestStop(any());
    }

    @Test
    @DisplayName("Запуск другого экземпляра: ставится stop_requested, статус не меняется")
    void testStopForeignInstance() {
        AgentRunEntity foreign = active();
        foreign.setInstanceId("host-b:8080");
        when(runService.getById(RUN_ID)).thenReturn(Mono.just(foreign), Mono.just(foreign));
        when(registry.find(RUN_ID)).thenReturn(Optional.empty());
        when(runService.requestStop(RUN_ID)).thenReturn(Mono.just(true));

        StepVerifier.create(service.stop(RUN_ID))
                .expectNextMatches(view -> view.run().getStatus() == AgentRunStatus.RUNNING)
                .verifyComplete();

        verify(runService).requestStop(RUN_ID);
        verify(runService, never()).finishIfActive(any(), any(), any(), any());
        verify(registry, never()).destroy(any());
    }

    @Test
    @DisplayName("Остановка неактивного запуска -> ImpossibleOperationException")
    void testStopInactive() {
        when(runService.getById(RUN_ID)).thenReturn(Mono.just(stopped()));

        StepVerifier.create(service.stop(RUN_ID)).expectError(ImpossibleOperationException.class).verify();

        verify(runService, never()).requestStop(any());
        verify(registry, never()).destroy(any());
    }

    @Test
    @DisplayName("Остановка неизвестного запуска -> NotFoundException")
    void testStopUnknown() {
        when(runService.getById(RUN_ID)).thenReturn(Mono.error(new NotFoundException("no run", "Запуск агента не найден")));

        StepVerifier.create(service.stop(RUN_ID)).expectError(NotFoundException.class).verify();
    }

    @Test
    @DisplayName("get возвращает запуск с названием задачи")
    void testGet() {
        when(runService.getById(RUN_ID)).thenReturn(Mono.just(active()));

        StepVerifier.create(service.get(RUN_ID))
                .expectNextMatches(view -> "Подготовить отчёт".equals(view.taskTitle()) && "TEAM-1".equals(view.taskKey()))
                .verifyComplete();
    }

    /** Активный запуск другого экземпляра: его остановка — запрос владельцу. */
    private AgentRunEntity foreign() {
        AgentRunEntity run = active();
        run.setId(java.util.UUID.randomUUID());
        run.setInstanceId("other-host:1");
        return run;
    }

    @Test
    @DisplayName("stopAll останавливает все активные запуски и возвращает их число")
    void testStopAllOk() {
        AgentRunEntity first = foreign();
        AgentRunEntity second = foreign();
        AgentRunEntity third = foreign();
        when(runService.findActive()).thenReturn(Flux.just(first, second, third));
        when(runService.requestStop(any())).thenReturn(Mono.empty());

        StepVerifier.create(service.stopAll()).expectNext(3).verifyComplete();

        verify(runService).requestStop(first.getId());
        verify(runService).requestStop(second.getId());
        verify(runService).requestStop(third.getId());
    }

    @Test
    @DisplayName("stopAll без активных запусков возвращает 0")
    void testStopAllNoActive() {
        when(runService.findActive()).thenReturn(Flux.empty());

        StepVerifier.create(service.stopAll()).expectNext(0).verifyComplete();

        verify(runService, never()).requestStop(any());
    }

    @Test
    @DisplayName("stopAll: сбой остановки одного запуска не мешает остальным")
    void testStopAllContinuesAfterFailure() {
        AgentRunEntity bad = foreign();
        AgentRunEntity good1 = foreign();
        AgentRunEntity good2 = foreign();
        when(runService.findActive()).thenReturn(Flux.just(bad, good1, good2));
        when(runService.requestStop(bad.getId())).thenReturn(Mono.error(new IllegalStateException("db")));
        when(runService.requestStop(good1.getId())).thenReturn(Mono.empty());
        when(runService.requestStop(good2.getId())).thenReturn(Mono.empty());

        StepVerifier.create(service.stopAll()).expectNext(2).verifyComplete();

        verify(runService).requestStop(good2.getId());
    }

    @Test
    @DisplayName("stopAll не трогает запуски, остановка которых уже запрошена")
    void testStopAllSkipsAlreadyRequested() {
        AgentRunEntity requested = foreign();
        requested.setStopRequested(true);
        AgentRunEntity fresh = foreign();
        when(runService.findActive()).thenReturn(Flux.just(requested, fresh));
        when(runService.requestStop(any())).thenReturn(Mono.empty());

        StepVerifier.create(service.stopAll()).expectNext(1).verifyComplete();

        verify(runService, never()).requestStop(requested.getId());
    }

    @Nested
    @DisplayName("Reconcile: остановка запусков у завершённых и Manual-задач")
    class Reconcile {

        private TaskEntity task(TaskStatus status, boolean manual) {
            TaskEntity task = createTestTask(status);
            task.setId(UUID.randomUUID());
            task.setAiExecution(!manual);
            return task;
        }

        private AgentRunEntity runOf(TaskEntity task) {
            AgentRunEntity run = foreign();
            run.setTaskId(task.getId());
            return run;
        }

        private AgentRunEntity localRunOf(TaskEntity task) {
            AgentRunEntity run = runOf(task);
            run.setInstanceId(INSTANCE_ID);
            return run;
        }

        @Test
        @DisplayName("Запуск задачи в DONE останавливается с причиной")
        void testStopsRunOfDoneTask() {
            TaskEntity done = task(TaskStatus.DONE, false);
            AgentRunEntity run = localRunOf(done);
            when(taskService.findAllLight(null)).thenReturn(Flux.just(done));
            when(runService.findActive()).thenReturn(Flux.just(run));
            when(registry.find(run.getId())).thenReturn(Optional.of(mock(Process.class)));
            when(runService.finishIfActive(run.getId(), AgentRunStatus.STOPPED, null, "задача переведена в DONE"))
                    .thenReturn(Mono.just(true));
            when(registry.destroy(run.getId())).thenReturn(true);

            StepVerifier.create(service.reconcile()).expectNext(1).verifyComplete();

            InOrder order = inOrder(runService, registry);
            order.verify(runService).finishIfActive(run.getId(), AgentRunStatus.STOPPED, null, "задача переведена в DONE");
            order.verify(registry).destroy(run.getId());
        }

        private AgentRunEntity localReview(TaskEntity task) {
            AgentRunEntity run = localRunOf(task);
            run.setKind(AgentRunKind.REVIEW);
            return run;
        }

        @Test
        @DisplayName("Запуск AI-Reviewer останавливается, если задачу вывели из CHECKING")
        void testStopsReviewWhenLeftChecking() {
            TaskEntity task = task(TaskStatus.ANALYSE, false);
            task.setAiCheck(true);
            AgentRunEntity run = localReview(task);
            when(taskService.findAllLight(null)).thenReturn(Flux.just(task));
            when(runService.findActive()).thenReturn(Flux.just(run));

            when(registry.find(run.getId())).thenReturn(Optional.of(mock(Process.class)));
            when(runService.finishIfActive(run.getId(), AgentRunStatus.STOPPED, null, "задача выведена из Checking")).thenReturn(Mono.just(true));
            when(registry.destroy(run.getId())).thenReturn(true);

            StepVerifier.create(service.reconcile()).expectNext(1).verifyComplete();

            verify(runService).finishIfActive(run.getId(), AgentRunStatus.STOPPED, null, "задача выведена из Checking");
        }

        @Test
        @DisplayName("Запуск AI-Reviewer останавливается, если снята галочка AI-Review")
        void testStopsReviewWhenAiCheckCleared() {
            TaskEntity task = task(TaskStatus.CHECKING, false);
            task.setAiCheck(false);
            AgentRunEntity run = localReview(task);
            when(taskService.findAllLight(null)).thenReturn(Flux.just(task));
            when(runService.findActive()).thenReturn(Flux.just(run));

            when(registry.find(run.getId())).thenReturn(Optional.of(mock(Process.class)));
            when(runService.finishIfActive(run.getId(), AgentRunStatus.STOPPED, null, "у задачи снята галочка AI-Review")).thenReturn(Mono.just(true));
            when(registry.destroy(run.getId())).thenReturn(true);

            StepVerifier.create(service.reconcile()).expectNext(1).verifyComplete();

            verify(runService).finishIfActive(run.getId(), AgentRunStatus.STOPPED, null, "у задачи снята галочка AI-Review");
        }

        @Test
        @DisplayName("Запуск AI-Reviewer в CHECKING с AI-Review не останавливается; запуск исполнителя в CHECKING тоже")
        void testKeepsReviewInChecking() {
            TaskEntity task = task(TaskStatus.CHECKING, false);
            task.setAiCheck(true);
            AgentRunEntity review = localReview(task);
            when(taskService.findAllLight(null)).thenReturn(Flux.just(task));
            when(runService.findActive()).thenReturn(Flux.just(review));

            StepVerifier.create(service.reconcile()).expectNext(0).verifyComplete();
            verify(runService, never()).finishIfActive(any(), any(), any(), any());
        }

        @Test
        @DisplayName("Запуск Manual-задачи останавливается с причиной")
        void testStopsRunOfManualTask() {
            TaskEntity manual = task(TaskStatus.IN_PROGRESS, true);
            AgentRunEntity run = localRunOf(manual);
            when(taskService.findAllLight(null)).thenReturn(Flux.just(manual));
            when(runService.findActive()).thenReturn(Flux.just(run));
            when(registry.find(run.getId())).thenReturn(Optional.of(mock(Process.class)));
            when(runService.finishIfActive(any(), any(), any(), any())).thenReturn(Mono.just(true));
            when(registry.destroy(run.getId())).thenReturn(true);

            StepVerifier.create(service.reconcile()).expectNext(1).verifyComplete();

            verify(runService).finishIfActive(run.getId(), AgentRunStatus.STOPPED, null,
                    "у задачи включено ручное исполнение");
        }

        @Test
        @DisplayName("Запуск задачи в CHECKING и обычной активной задачи не трогается")
        void testKeepsRunOfCheckingTask() {
            TaskEntity checking = task(TaskStatus.CHECKING, false);
            TaskEntity working = task(TaskStatus.IN_PROGRESS, false);
            when(taskService.findAllLight(null)).thenReturn(Flux.just(checking, working));
            when(runService.findActive()).thenReturn(Flux.just(runOf(checking), runOf(working)));

            StepVerifier.create(service.reconcile()).expectNext(0).verifyComplete();

            verify(runService, never()).requestStop(any());
            verify(runService, never()).finishIfActive(any(), any(), any(), any());
        }

        @Test
        @DisplayName("Запуск с уже запрошенной остановкой пропускается")
        void testSkipsRunWithStopRequested() {
            TaskEntity done = task(TaskStatus.DONE, false);
            AgentRunEntity run = runOf(done);
            run.setStopRequested(true);
            when(taskService.findAllLight(null)).thenReturn(Flux.just(done));
            when(runService.findActive()).thenReturn(Flux.just(run));

            StepVerifier.create(service.reconcile()).expectNext(0).verifyComplete();

            verify(runService, never()).requestStop(any());
        }

        @Test
        @DisplayName("Запуск без задачи и запуск несуществующей задачи не трогаются")
        void testIgnoresRunWithoutTaskOrWithMissingTask() {
            AgentRunEntity noTask = foreign();
            noTask.setTaskId(null);
            AgentRunEntity missing = foreign();
            missing.setTaskId(UUID.randomUUID());
            when(taskService.findAllLight(null)).thenReturn(Flux.empty());
            when(runService.findActive()).thenReturn(Flux.just(noTask, missing));

            StepVerifier.create(service.reconcile()).expectNext(0).verifyComplete();

            verify(runService, never()).requestStop(any());
        }

        @Test
        @DisplayName("Запуск другого экземпляра получает запрос остановки")
        void testRemoteRunGetsStopRequest() {
            TaskEntity done = task(TaskStatus.DONE, false);
            AgentRunEntity run = runOf(done);
            when(taskService.findAllLight(null)).thenReturn(Flux.just(done));
            when(runService.findActive()).thenReturn(Flux.just(run));
            when(registry.find(run.getId())).thenReturn(Optional.empty());
            when(runService.requestStop(run.getId())).thenReturn(Mono.just(true));

            StepVerifier.create(service.reconcile()).expectNext(1).verifyComplete();

            verify(runService).requestStop(run.getId());
        }

        @Test
        @DisplayName("Сбой остановки одного запуска не мешает остальным")
        void testFailureOfOneRunDoesNotStopOthers() {
            TaskEntity done = task(TaskStatus.DONE, false);
            AgentRunEntity bad = runOf(done);
            AgentRunEntity good = runOf(done);
            when(taskService.findAllLight(null)).thenReturn(Flux.just(done));
            when(runService.findActive()).thenReturn(Flux.just(bad, good));
            when(registry.find(any())).thenReturn(Optional.empty());
            when(runService.requestStop(bad.getId())).thenReturn(Mono.error(new IllegalStateException("db")));
            when(runService.requestStop(good.getId())).thenReturn(Mono.just(true));

            StepVerifier.create(service.reconcile()).expectNext(1).verifyComplete();

            verify(runService).requestStop(good.getId());
        }
    }
}
