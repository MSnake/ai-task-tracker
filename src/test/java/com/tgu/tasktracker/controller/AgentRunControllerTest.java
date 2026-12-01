package com.tgu.tasktracker.controller;

import static com.tgu.tasktracker.TestHelper.RUN_ID;
import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static com.tgu.tasktracker.TestHelper.createTestRun;
import static org.mockito.Mockito.when;

import com.tgu.tasktracker.config.ReactiveContextFilter;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.exception.handler.GlobalExceptionHandler;
import com.tgu.tasktracker.mapper.entity.AgentRunEntityMapperImpl;
import com.tgu.tasktracker.mapper.function.AgentRunResultMapper;
import com.tgu.tasktracker.service.AgentLogService;
import com.tgu.tasktracker.service.AgentRunService;
import com.tgu.tasktracker.service.AgentRunView;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@WebFluxTest(AgentRunController.class)
@ContextConfiguration(classes = {AgentRunController.class, GlobalExceptionHandler.class, ReactiveContextFilter.class,
        AgentRunResultMapper.class, AgentRunEntityMapperImpl.class})
@DisplayName("Класс AgentRunController")
class AgentRunControllerTest {

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private AgentRunService runService;

    @MockitoBean
    private AgentLogService logService;

    private AgentRunView view(AgentRunStatus status, boolean active) {
        return new AgentRunView(createTestRun(status, active), "Подготовить отчёт", "TEAM-1", 3);
    }

    @Test
    @DisplayName("GET /api/v1/agent/run отдаёт номер попытки и лимит попыток")
    void testListContainsAttempts() {
        AgentRunView withAttempt = view(AgentRunStatus.FAILED, false);
        withAttempt.run().setAttempt(2);
        when(runService.list(null, null, null)).thenReturn(Flux.just(withAttempt));

        client.get().uri("/api/v1/agent/run").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].attempt").isEqualTo(2)
                .jsonPath("$[0].maxAttempts").isEqualTo(3);
    }

    @Test
    @DisplayName("GET /api/v1/agent/run передаёт фильтры в сервис и отдаёт запуски с названием задачи")
    void testList() {
        when(runService.list(null, AgentRunStatus.RUNNING, true)).thenReturn(Flux.just(view(AgentRunStatus.RUNNING, true)));

        client.get().uri("/api/v1/agent/run?status=RUNNING&active=true").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].id").isEqualTo(RUN_ID.toString())
                .jsonPath("$[0].taskId").isEqualTo(TASK_ID.toString())
                .jsonPath("$[0].taskTitle").isEqualTo("Подготовить отчёт")
                .jsonPath("$[0].taskKey").isEqualTo("TEAM-1")
                .jsonPath("$[0].status").isEqualTo("RUNNING")
                .jsonPath("$[0].active").isEqualTo(true)
                .jsonPath("$[0].stopRequested").isEqualTo(false);
    }

    @Test
    @DisplayName("GET /api/v1/agent/run фильтр по задаче")
    void testListByTask() {
        when(runService.list(TASK_ID, null, null)).thenReturn(Flux.empty());

        client.get().uri("/api/v1/agent/run?taskId=" + TASK_ID).exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.length()").isEqualTo(0);
    }

    @Test
    @DisplayName("Неизвестный статус в фильтре -> 400")
    void testBadStatus() {
        client.get().uri("/api/v1/agent/run?status=BAD").exchange().expectStatus().isBadRequest();
    }

    @Test
    @DisplayName("GET /api/v1/agent/run/{id} возвращает запуск")
    void testGet() {
        when(runService.get(RUN_ID)).thenReturn(Mono.just(view(AgentRunStatus.SUCCESS, false)));

        client.get().uri("/api/v1/agent/run/" + RUN_ID).exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("SUCCESS").jsonPath("$.active").isEqualTo(false);
    }

    @Test
    @DisplayName("Неизвестный запуск -> 404 с сообщением на русском")
    void testGetNotFound() {
        when(runService.get(RUN_ID)).thenReturn(Mono.error(
                new NotFoundException("Agent run not found: " + RUN_ID, "Запуск агента не найден")));

        client.get().uri("/api/v1/agent/run/" + RUN_ID).exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.message").isEqualTo("Запуск агента не найден");
    }

    @Test
    @DisplayName("GET /api/v1/agent/run/{id}/log отдаёт текст лога в UTF-8")
    void testLog() {
        when(logService.readTail(RUN_ID, 5)).thenReturn(Mono.just("вывод агента\nстрока 2"));

        client.get().uri("/api/v1/agent/run/" + RUN_ID + "/log?tail=5").exchange()
                .expectStatus().isOk()
                .expectHeader().contentType("text/plain;charset=UTF-8")
                .expectBody(String.class).isEqualTo("вывод агента\nстрока 2");
    }

    @Test
    @DisplayName("Лог без параметра tail использует значение по умолчанию (null)")
    void testLogDefaultTail() {
        when(logService.readTail(RUN_ID, null)).thenReturn(Mono.just(""));

        client.get().uri("/api/v1/agent/run/" + RUN_ID + "/log").exchange()
                .expectStatus().isOk().expectBody(String.class).isEqualTo("");
    }

    @Test
    @DisplayName("Недопустимый tail -> 422")
    void testLogInvalidTail() {
        when(logService.readTail(RUN_ID, 0)).thenReturn(Mono.error(new ValidationException("bad tail",
                "Размер хвоста лога должен быть от 1 до 2048 КБ")));

        client.get().uri("/api/v1/agent/run/" + RUN_ID + "/log?tail=0").exchange()
                .expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.message").isEqualTo("Размер хвоста лога должен быть от 1 до 2048 КБ");
    }

    @Test
    @DisplayName("POST /api/v1/agent/run/{id}/stop возвращает остановленный запуск")
    void testStop() {
        when(runService.stop(RUN_ID)).thenReturn(Mono.just(view(AgentRunStatus.STOPPED, false)));

        client.post().uri("/api/v1/agent/run/" + RUN_ID + "/stop").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("STOPPED").jsonPath("$.active").isEqualTo(false);
    }

    @Test
    @DisplayName("Остановка неактивного запуска -> 409 «Агент уже не работает»")
    void testStopInactive() {
        when(runService.stop(RUN_ID)).thenReturn(Mono.error(
                new ImpossibleOperationException("Agent run is not active", "Агент уже не работает")));

        client.post().uri("/api/v1/agent/run/" + RUN_ID + "/stop").exchange()
                .expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.message").isEqualTo("Агент уже не работает");
    }

    @Test
    @DisplayName("Некорректный идентификатор запуска -> 400")
    void testBadId() {
        client.post().uri("/api/v1/agent/run/abc/stop").exchange().expectStatus().isBadRequest();
    }

    @Test
    @DisplayName("POST /api/v1/agent/run/stop-all останавливает все запуски и возвращает их число")
    void testStopAllOk() {
        when(runService.stopAll()).thenReturn(Mono.just(2));

        client.post().uri("/api/v1/agent/run/stop-all").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.stopped").isEqualTo(2);
    }
}
