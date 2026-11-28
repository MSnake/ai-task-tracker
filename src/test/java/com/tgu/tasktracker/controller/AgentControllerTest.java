package com.tgu.tasktracker.controller;

import static com.tgu.tasktracker.TestHelper.RUN_ID;
import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static com.tgu.tasktracker.TestHelper.createTestRun;
import static org.mockito.Mockito.when;

import java.util.List;

import com.tgu.tasktracker.config.ReactiveContextFilter;
import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.exception.handler.GlobalExceptionHandler;
import com.tgu.tasktracker.mapper.entity.AgentRunEntityMapperImpl;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.service.AgentDispatcher;
import com.tgu.tasktracker.service.AgentLaunchService;
import com.tgu.tasktracker.service.AgentModelService;
import com.tgu.tasktracker.service.AgentModels;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.core.publisher.Mono;

@WebFluxTest(AgentController.class)
@ContextConfiguration(classes = {AgentController.class, GlobalExceptionHandler.class, ReactiveContextFilter.class,
        AgentRunEntityMapperImpl.class})
@DisplayName("Класс AgentController")
class AgentControllerTest {

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private AgentLaunchService launchService;

    @MockitoBean
    private AgentModelService modelService;

    @MockitoBean
    private AgentDispatcher dispatcher;

    private AgentRunEntity run(boolean forTask) {
        AgentRunEntity run = createTestRun(AgentRunStatus.RUNNING, true);
        run.setPid(7L);
        run.setTaskId(forTask ? TASK_ID : null);
        return run;
    }

    @Test
    @DisplayName("GET /api/v1/agent возвращает доступных агентов с отметкой по умолчанию")
    void testListAgents() {
        when(launchService.listAvailable()).thenReturn(Mono.just(List.of(
                new AppProperties.Profile("pi", "pi", List.of("pi")),
                new AppProperties.Profile("codex", "Codex", List.of("codex")))));
        when(launchService.defaultAgentId()).thenReturn(Mono.just("pi"));

        client.get().uri("/api/v1/agent").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[0].id").isEqualTo("pi").jsonPath("$[0].isDefault").isEqualTo(true)
                .jsonPath("$[1].id").isEqualTo("codex").jsonPath("$[1].isDefault").isEqualTo(false);
    }

    @Test
    @DisplayName("GET /api/v1/agent без установленных агентов возвращает пустой список")
    void testListAgentsEmpty() {
        when(launchService.listAvailable()).thenReturn(Mono.just(List.of()));
        when(launchService.defaultAgentId()).thenReturn(Mono.empty());

        client.get().uri("/api/v1/agent").exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.length()").isEqualTo(0);
    }

    @Test
    @DisplayName("POST /api/v1/agent/run?workspaceCode=TEAM запускает пакет и возвращает итоги")
    void testRunBatch() {
        when(launchService.runBatch("TEAM")).thenReturn(Mono.just(
                new AgentLaunchService.BatchRunResult(List.of(run(true)), 3, 1, 1)));

        client.post().uri("/api/v1/agent/run?workspaceCode=TEAM").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.eligible").isEqualTo(3)
                .jsonPath("$.started").isEqualTo(1)
                .jsonPath("$.failed").isEqualTo(1)
                .jsonPath("$.skippedByLimit").isEqualTo(1)
                .jsonPath("$.runs.length()").isEqualTo(1)
                .jsonPath("$.runs[0].taskId").isEqualTo(TASK_ID.toString())
                .jsonPath("$.runs[0].id").isEqualTo(RUN_ID.toString());
    }

    @Test
    @DisplayName("POST /api/v1/agent/run без параметра передаёт null (все области)")
    void testRunBatchAll() {
        when(launchService.runBatch(null)).thenReturn(Mono.just(new AgentLaunchService.BatchRunResult(List.of(), 0, 0, 0)));

        client.post().uri("/api/v1/agent/run").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.eligible").isEqualTo(0).jsonPath("$.runs.length()").isEqualTo(0);
    }

    @Test
    @DisplayName("POST /api/v1/agent/run с неизвестным кодом области -> 404")
    void testRunBatchUnknownWorkspace() {
        when(launchService.runBatch("NOPE")).thenReturn(Mono.error(
                new NotFoundException("Workspace not found", "Рабочая область не найдена")));

        client.post().uri("/api/v1/agent/run?workspaceCode=NOPE").exchange().expectStatus().isNotFound();
    }

    @Test
    @DisplayName("Запуск задачи возвращает каталог задачи")
    void testRunTaskDirectory() {
        AgentRunEntity withDirectory = run(true);
        withDirectory.setDirectoryPath("workspaces/TEAM/TEAM-1");
        when(launchService.runForTask(TASK_ID)).thenReturn(Mono.just(withDirectory));

        client.post().uri("/api/v1/task/" + TASK_ID + "/agent/run").exchange()
                .expectStatus().isAccepted()
                .expectBody().jsonPath("$.directoryPath").isEqualTo("workspaces/TEAM/TEAM-1");
    }

    @Test
    @DisplayName("POST /api/v1/task/{id}/agent/run запускает агента для задачи")
    void testRunTask() {
        when(launchService.runForTask(TASK_ID)).thenReturn(Mono.just(run(true)));

        client.post().uri("/api/v1/task/" + TASK_ID + "/agent/run").exchange()
                .expectStatus().isAccepted()
                .expectBody().jsonPath("$.taskId").isEqualTo(TASK_ID.toString());
    }

    @Test
    @DisplayName("Manual-задача или уже запущенный агент -> 409 с сообщением")
    void testConflict() {
        when(launchService.runForTask(TASK_ID)).thenReturn(Mono.error(
                new ImpossibleOperationException("Manual", "Задача помечена как Manual: агентам запрещено брать её в работу")));

        client.post().uri("/api/v1/task/" + TASK_ID + "/agent/run").exchange()
                .expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.message").isEqualTo("Задача помечена как Manual: агентам запрещено брать её в работу");
    }

    @Test
    @DisplayName("Некорректный идентификатор -> 400")
    void testBadId() {
        client.post().uri("/api/v1/task/abc/agent/run").exchange().expectStatus().isBadRequest();
    }

    @Test
    @DisplayName("GET /api/v1/agent/{id}/model возвращает модели с отметкой модели по умолчанию")
    void testListModels() {
        when(modelService.getModels("pi")).thenReturn(Mono.just(new AgentModels(
                List.of("openrouter/a", "openrouter/b"), "openrouter/b")));

        client.get().uri("/api/v1/agent/pi/model").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[0].id").isEqualTo("openrouter/a").jsonPath("$[0].isDefault").isEqualTo(false)
                .jsonPath("$[1].id").isEqualTo("openrouter/b").jsonPath("$[1].isDefault").isEqualTo(true);
    }

    @Test
    @DisplayName("GET /api/v1/agent/{id}/model без известной модели по умолчанию -> ни одна не помечена")
    void testListModelsNoDefault() {
        when(modelService.getModels("claude")).thenReturn(Mono.just(new AgentModels(List.of("sonnet"), null)));

        client.get().uri("/api/v1/agent/claude/model").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$[0].isDefault").isEqualTo(false);
    }

    @Test
    @DisplayName("GET /api/v1/agent/{id}/model для неустановленного агента -> 404")
    void testListModelsUnknownAgent() {
        when(modelService.getModels("nope")).thenReturn(Mono.error(
                new NotFoundException("Agent is not available: nope", "Агент не найден среди установленных: nope")));

        client.get().uri("/api/v1/agent/nope/model").exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.message").isEqualTo("Агент не найден среди установленных: nope");
    }

    @Test
    @DisplayName("GET /api/v1/agent/dispatcher возвращает состояние диспетчера")
    void testDispatcherStatusOk() {
        when(dispatcher.status()).thenReturn(new AgentDispatcher.Status(true, java.time.Duration.ofSeconds(30),
                java.time.Instant.parse("2026-11-29T10:00:00Z")));

        client.get().uri("/api/v1/agent/dispatcher").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.enabled").isEqualTo(true)
                .jsonPath("$.interval").isEqualTo("PT30S")
                .jsonPath("$.lastTickAt").isEqualTo("2026-11-29T10:00:00Z");
    }

    @Test
    @DisplayName("GET /api/v1/agent/dispatcher до первого тика: lastTickAt пуст")
    void testDispatcherStatusNoTickYet() {
        when(dispatcher.status()).thenReturn(new AgentDispatcher.Status(false, java.time.Duration.ofSeconds(30), null));

        client.get().uri("/api/v1/agent/dispatcher").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.enabled").isEqualTo(false)
                .jsonPath("$.lastTickAt").doesNotExist();
    }
}
