package com.tgu.tasktracker.service.entity;

import static com.tgu.tasktracker.TestHelper.RUN_ID;
import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static com.tgu.tasktracker.TestHelper.createTestRun;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.projection.TaskLastRun;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.dao.repository.AgentRunR2dbcRepository;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.NotFoundException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("Класс AgentRunEntityService")
class AgentRunEntityServiceTest {

    private final AgentRunR2dbcRepository repository = mock(AgentRunR2dbcRepository.class);
    private final AgentRunEntityService service = new AgentRunEntityService(repository);

    @Nested
    @DisplayName("Регистрация запуска")
    class Register {

        @Test
        @DisplayName("Сохраняет запуск")
        void testOk() {
            AgentRunEntity run = createTestRun(AgentRunStatus.RUNNING, true);
            when(repository.save(run)).thenReturn(Mono.just(run));

            StepVerifier.create(service.register(run)).expectNext(run).verifyComplete();
        }

        @Test
        @DisplayName("Нарушение уникальности активного запуска превращается в ImpossibleOperationException")
        void testDuplicate() {
            AgentRunEntity run = createTestRun(AgentRunStatus.RUNNING, true);
            when(repository.save(run)).thenReturn(Mono.error(new DataIntegrityViolationException("uq_agent_run_active_task")));

            StepVerifier.create(service.register(run)).expectError(ImpossibleOperationException.class).verify();
        }
    }

    @Nested
    @DisplayName("Получение запуска")
    class GetById {

        @Test
        @DisplayName("Возвращает запуск")
        void testOk() {
            AgentRunEntity run = createTestRun(AgentRunStatus.RUNNING, true);
            when(repository.findById(RUN_ID)).thenReturn(Mono.just(run));

            StepVerifier.create(service.getById(RUN_ID)).expectNext(run).verifyComplete();
        }

        @Test
        @DisplayName("Неизвестный запуск — NotFoundException")
        void testNotFound() {
            when(repository.findById(RUN_ID)).thenReturn(Mono.empty());

            StepVerifier.create(service.getById(RUN_ID)).expectError(NotFoundException.class).verify();
        }
    }

    @Nested
    @DisplayName("Завершение и остановка")
    class Finish {

        @Test
        @DisplayName("finishIfActive возвращает true, если строка обновлена, и передаёт имя статуса и время в мс")
        void testUpdated() {
            when(repository.finishIfActive(eq(RUN_ID), eq("STOPPED"), any(), anyLong(), eq("причина")))
                    .thenReturn(Mono.just(1));

            StepVerifier.create(service.finishIfActive(RUN_ID, AgentRunStatus.STOPPED, null, "причина"))
                    .expectNext(true).verifyComplete();
        }

        @Test
        @DisplayName("finishIfActive возвращает false, если запуск уже завершён")
        void testAlreadyFinished() {
            when(repository.finishIfActive(eq(RUN_ID), eq("FAILED"), eq(1), anyLong(), any()))
                    .thenReturn(Mono.just(0));

            StepVerifier.create(service.finishIfActive(RUN_ID, AgentRunStatus.FAILED, 1, null))
                    .expectNext(false).verifyComplete();
        }

        @Test
        @DisplayName("requestStop возвращает true только при обновлении активной строки")
        void testRequestStop() {
            when(repository.requestStop(RUN_ID)).thenReturn(Mono.just(1));

            StepVerifier.create(service.requestStop(RUN_ID)).expectNext(true).verifyComplete();
        }

        @Test
        @DisplayName("updatePid записывает pid")
        void testUpdatePid() {
            when(repository.updatePid(RUN_ID, 4242L)).thenReturn(Mono.just(1));

            StepVerifier.create(service.updatePid(RUN_ID, 4242L)).verifyComplete();
            verify(repository).updatePid(RUN_ID, 4242L);
        }
    }

    @Nested
    @DisplayName("Выборки")
    class Search {

        @Test
        @DisplayName("search передаёт имя статуса и фильтры в репозиторий")
        void testSearch() {
            AgentRunEntity run = createTestRun(AgentRunStatus.STOPPED, false);
            when(repository.search(TASK_ID, "STOPPED", false)).thenReturn(Flux.just(run));

            StepVerifier.create(service.search(TASK_ID, AgentRunStatus.STOPPED, false)).expectNext(run).verifyComplete();
        }

        @Test
        @DisplayName("search без фильтров передаёт null")
        void testSearchAll() {
            when(repository.search(null, null, null)).thenReturn(Flux.empty());

            StepVerifier.create(service.search(null, null, null)).verifyComplete();
        }

        @Test
        @DisplayName("findActive и findAllByIds делегируют репозиторию")
        void testFind() {
            AgentRunEntity run = createTestRun(AgentRunStatus.RUNNING, true);
            when(repository.findByActiveTrue()).thenReturn(Flux.just(run));
            when(repository.findAllById(List.of(RUN_ID))).thenReturn(Flux.just(run));

            StepVerifier.create(service.findActive()).expectNext(run).verifyComplete();
            StepVerifier.create(service.findAllByIds(List.of(RUN_ID))).expectNext(run).verifyComplete();
        }
    }

    @Nested
    @DisplayName("Время последнего завершения запуска по задачам")
    class LastFinishedByTask {

        @Test
        @DisplayName("Проекции превращаются в карту «задача → момент завершения»")
        void testLastFinishedByTaskOk() {
            UUID otherTask = UUID.randomUUID();
            when(repository.findLastFinishedByTask()).thenReturn(Flux.just(
                    new TaskLastRun(TASK_ID, 1_700_000_000_000L, "FAILED", 1),
                    new TaskLastRun(otherTask, 1_700_000_005_000L, "SUCCESS", 1)));

            StepVerifier.create(service.lastFinishedByTask())
                    .expectNext(Map.of(TASK_ID, Instant.ofEpochMilli(1_700_000_000_000L),
                            otherTask, Instant.ofEpochMilli(1_700_000_005_000L)))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Нет завершённых запусков — пустая карта")
        void testLastFinishedByTaskEmpty() {
            when(repository.findLastFinishedByTask()).thenReturn(Flux.empty());

            StepVerifier.create(service.lastFinishedByTask()).expectNext(Map.of()).verifyComplete();
        }
    }

    @Nested
    @DisplayName("Последний запуск по задачам")
    class LastRunByTask {

        @Test
        @DisplayName("Проекции превращаются в карту «задача → последний запуск»")
        void testLastRunByTaskOk() {
            when(repository.findLastRunByTask()).thenReturn(Flux.just(
                    new TaskLastRun(TASK_ID, 1_700_000_000_000L, "FAILED", 2)));

            StepVerifier.create(service.lastRunByTask())
                    .expectNext(Map.of(TASK_ID, new AgentRunEntityService.LastRun(
                            Instant.ofEpochMilli(1_700_000_000_000L), AgentRunStatus.FAILED, 2)))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Нет завершённых запусков — пустая карта")
        void testLastRunByTaskEmpty() {
            when(repository.findLastRunByTask()).thenReturn(Flux.empty());

            StepVerifier.create(service.lastRunByTask()).expectNext(Map.of()).verifyComplete();
        }
    }
}
