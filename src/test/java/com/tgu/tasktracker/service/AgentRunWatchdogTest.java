package com.tgu.tasktracker.service;

import static com.tgu.tasktracker.TestHelper.INSTANCE_ID;
import static com.tgu.tasktracker.TestHelper.RUN_ID;
import static com.tgu.tasktracker.TestHelper.createTestRun;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.service.workflow.WorkflowService;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("Класс AgentRunWatchdog")
class AgentRunWatchdogTest {

    private static final String ORPHAN_MESSAGE = "Процесс агента недоступен после перезапуска сервера";

    private final AgentRunEntityService runService = mock(AgentRunEntityService.class);
    private final AgentProcessRegistry registry = mock(AgentProcessRegistry.class);
    private final AppProperties properties = new AppProperties();
    private final Instant now = Instant.now();
    private AgentRunWatchdog watchdog;

    @TempDir
    Path dir;

    @BeforeEach
    void setUp() {
        properties.setInstanceId(INSTANCE_ID);
        properties.getAgent().setIdleTimeout(Duration.ofMinutes(30));
        properties.getAgent().setWorkflowFile(Path.of("build", "no-such-workflow.md").toString());
        watchdog = new AgentRunWatchdog(runService, registry, properties, new WorkflowService(properties));
        when(registry.ids()).thenReturn(Set.of());
        when(registry.find(any())).thenReturn(Optional.empty());
        when(runService.findAllByIds(any())).thenReturn(Flux.empty());
        when(runService.findActive()).thenReturn(Flux.empty());
        when(runService.finishIfActive(any(), any(), any(), any())).thenReturn(Mono.just(true));
    }

    /** Активный запуск; лог — файл, изменённый указанное число минут назад (null — файла нет). */
    private AgentRunEntity run(boolean stopRequested, String instanceId, Integer logAgeMinutes) throws IOException {
        AgentRunEntity run = createTestRun(AgentRunStatus.RUNNING, true);
        run.setStopRequested(stopRequested);
        run.setInstanceId(instanceId);
        run.setStartedAt(now.minus(Duration.ofMinutes(5)));
        Path log = dir.resolve("agent.log");
        run.setLogFile(log.toString());
        if (logAgeMinutes != null) {
            Files.writeString(log, "вывод агента");
            Files.setLastModifiedTime(log, FileTime.from(now.minus(Duration.ofMinutes(logAgeMinutes))));
        }
        return run;
    }

    private void check() {
        StepVerifier.create(watchdog.check(now)).verifyComplete();
    }

    @Test
    @DisplayName("Локальный процесс с stop_requested: запись STOPPED и завершение процесса")
    void testKillsProcessWhenStopRequested() throws IOException {
        when(registry.ids()).thenReturn(Set.of(RUN_ID));
        when(runService.findAllByIds(Set.of(RUN_ID))).thenReturn(Flux.just(run(true, INSTANCE_ID, 1)));

        check();

        verify(runService).finishIfActive(RUN_ID, AgentRunStatus.STOPPED, null, null);
        verify(registry).destroy(RUN_ID);
    }

    @Test
    @DisplayName("Локальный процесс без строки в БД (задачу удалили): процесс завершается, запись не нужна")
    void testKillsProcessWithoutRow() {
        when(registry.ids()).thenReturn(Set.of(RUN_ID));

        check();

        verify(registry).destroy(RUN_ID);
        verify(runService, never()).finishIfActive(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Локальный процесс при уже неактивной строке: процесс завершается без повторной записи")
    void testKillsProcessWhenRowInactive() {
        when(registry.ids()).thenReturn(Set.of(RUN_ID));
        when(runService.findAllByIds(Set.of(RUN_ID)))
                .thenReturn(Flux.just(createTestRun(AgentRunStatus.STOPPED, false)));

        check();

        verify(registry).destroy(RUN_ID);
        verify(runService, never()).finishIfActive(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Запрос остановки к запуску этого экземпляра без процесса (после перезапуска) -> STOPPED")
    void testOrphanStopRequestedOwnInstance() throws IOException {
        when(runService.findActive()).thenReturn(Flux.just(run(true, INSTANCE_ID, 1)));

        check();

        verify(runService, times(1)).finishIfActive(RUN_ID, AgentRunStatus.STOPPED, null, ORPHAN_MESSAGE);
    }

    @Test
    @DisplayName("Запрос остановки к запуску другого экземпляра не трогается")
    void testForeignStopRequestUntouched() throws IOException {
        when(runService.findActive()).thenReturn(Flux.just(run(true, "host-b:8080", 1)));

        check();

        verify(runService, never()).finishIfActive(any(), any(), any(), any());
        verify(registry, never()).destroy(any());
    }

    @Test
    @DisplayName("Лог не менялся дольше idle-timeout -> STOPPED с причиной")
    void testIdleRunStopped() throws IOException {
        when(runService.findActive()).thenReturn(Flux.just(run(false, "host-b:8080", 31)));

        check();

        verify(runService).finishIfActive(eq(RUN_ID), eq(AgentRunStatus.STOPPED), isNull(), contains("Нет активности"));
    }

    @Test
    @DisplayName("Живой запуск (лог менялся минуту назад) не затрагивается")
    void testActiveRunUntouched() throws IOException {
        when(runService.findActive()).thenReturn(Flux.just(run(false, INSTANCE_ID, 1)));

        check();

        verify(runService, never()).finishIfActive(any(), any(), any(), any());
        verify(registry, never()).destroy(any());
    }

    @Test
    @DisplayName("Файла лога нет: простой считается от started_at")
    void testMissingLogUsesStartedAt() throws IOException {
        AgentRunEntity old = run(false, INSTANCE_ID, null);
        old.setStartedAt(now.minus(Duration.ofMinutes(31)));
        AgentRunEntity fresh = run(false, INSTANCE_ID, null);
        fresh.setId(java.util.UUID.randomUUID());
        fresh.setStartedAt(now.minus(Duration.ofMinutes(5)));
        when(runService.findActive()).thenReturn(Flux.just(old, fresh));

        check();

        verify(runService).finishIfActive(eq(RUN_ID), eq(AgentRunStatus.STOPPED), isNull(), contains("Нет активности"));
        verify(runService, times(1)).finishIfActive(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Простаивающий запуск с локальным процессом: процесс тоже завершается")
    void testIdleLocalProcessDestroyed() throws IOException {
        when(runService.findActive()).thenReturn(Flux.just(run(false, INSTANCE_ID, 31)));
        when(registry.find(RUN_ID)).thenReturn(Optional.of(mock(Process.class)));

        check();

        verify(registry).destroy(RUN_ID);
    }

    @Test
    @DisplayName("Ошибка одного шага не мешает остальным")
    void testStepFailureDoesNotBreakOthers() throws IOException {
        when(registry.ids()).thenReturn(Set.of(RUN_ID));
        when(runService.findAllByIds(any())).thenReturn(Flux.error(new IllegalStateException("db down")));
        when(runService.findActive()).thenReturn(Flux.just(run(false, "host-b:8080", 31)));

        check();

        verify(runService).finishIfActive(eq(RUN_ID), eq(AgentRunStatus.STOPPED), isNull(), contains("Нет активности"));
    }

    private static <T> T eq(T value) {
        return org.mockito.ArgumentMatchers.eq(value);
    }
}
