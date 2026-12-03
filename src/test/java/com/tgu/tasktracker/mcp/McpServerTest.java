package com.tgu.tasktracker.mcp;

import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static com.tgu.tasktracker.TestHelper.createTestTask;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.List;

import com.tgu.tasktracker.config.McpConfig;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.mapper.entity.TaskEntityMapperImpl;
import com.tgu.tasktracker.mapper.entity.TaskArtifactEntityMapperImpl;
import com.tgu.tasktracker.mapper.entity.TaskCommentEntityMapperImpl;
import com.tgu.tasktracker.mapper.entity.TaskQuestionEntityMapperImpl;
import com.tgu.tasktracker.mapper.function.TaskResultMapper;
import com.tgu.tasktracker.service.ActorType;
import com.tgu.tasktracker.service.TaskBoardService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.core.publisher.Mono;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.ai.mcp.server.type=SYNC",
        "spring.ai.mcp.server.protocol=STREAMABLE",
        "spring.ai.mcp.server.streamable-http.mcp-endpoint=/mcp",
        "spring.ai.mcp.server.name=ai-task-tracker"
})
@DisplayName("MCP-сервер /mcp")
class McpServerTest {

    private static final String INIT = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26",
            "capabilities":{},"clientInfo":{"name":"test","version":"1"}}}""";

    @SpringBootConfiguration
    @EnableAutoConfiguration(excludeName = {
            "org.springframework.boot.autoconfigure.r2dbc.R2dbcAutoConfiguration",
            "org.springframework.boot.autoconfigure.data.r2dbc.R2dbcDataAutoConfiguration",
            "org.springframework.boot.autoconfigure.data.r2dbc.R2dbcRepositoriesAutoConfiguration",
            "org.springframework.boot.autoconfigure.r2dbc.R2dbcTransactionManagerAutoConfiguration",
            "org.springframework.boot.autoconfigure.liquibase.LiquibaseAutoConfiguration",
            "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration",
            "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration",
            "org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration"
    })
    @Import({McpConfig.class, TaskMcpTools.class, TaskEntityMapperImpl.class, TaskQuestionEntityMapperImpl.class, TaskCommentEntityMapperImpl.class, TaskArtifactEntityMapperImpl.class,
            TaskResultMapper.class})
    static class TestApplication {
    }

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private TaskBoardService boardService;

    private WebTestClient.RequestBodySpec post(String sessionId) {
        WebTestClient.RequestBodySpec spec = client.post().uri("/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM);
        if (sessionId != null) {
            spec.header("Mcp-Session-Id", sessionId);
        }
        return spec;
    }

    private String initializeSession() {
        String sessionId = post(null).bodyValue(INIT).exchange()
                .expectStatus().isOk()
                .returnResult(String.class).getResponseHeaders().getFirst("Mcp-Session-Id");
        assertNotNull(sessionId);
        post(sessionId).bodyValue("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}").exchange()
                .expectStatus().is2xxSuccessful();
        return sessionId;
    }

    private String call(String sessionId, String body) {
        return post(sessionId).bodyValue(body).exchange()
                .expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();
    }

    @Test
    @DisplayName("tools/list возвращает все инструменты")
    void testToolsList() {
        String sessionId = initializeSession();

        String body = call(sessionId, "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}");

        List.of("list_tasks", "get_task", "create_task", "update_task", "move_task", "ask_question",
                        "record_answer", "wait_for_answer", "get_unanswered_questions", "set_solution", "add_link", "add_artifact")
                .forEach(name -> assertTrue(body.contains("\"" + name + "\""), "Нет инструмента " + name + ": " + body));
    }

    @Test
    @DisplayName("tools/call move_task отдаёт JSON задачи")
    void testMoveTaskCall() {
        when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.just(createTestTask(TaskStatus.BACKLOG)));
        when(boardService.changeStatus(TASK_ID, TaskStatus.REVISION, ActorType.AGENT))
                .thenReturn(Mono.just(createTestTask(TaskStatus.REVISION)));
        String sessionId = initializeSession();

        String body = call(sessionId, "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":"
                + "{\"name\":\"move_task\",\"arguments\":{\"taskId\":\"" + TASK_ID + "\",\"status\":\"REVISION\"}}}");

        assertTrue(body.contains("REVISION"), body);
        assertTrue(body.contains("2026-10-21T10:00:00Z"), body);
    }

    @Test
    @DisplayName("Ошибка сервиса возвращается как ошибка tool с сообщением")
    void testToolError() {
        when(boardService.getTask(TASK_ID)).thenReturn(Mono.error(
                new com.tgu.tasktracker.exception.NotFoundException("Task not found: " + TASK_ID, "Задача не найдена")));
        String sessionId = initializeSession();

        String body = call(sessionId, "{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\",\"params\":"
                + "{\"name\":\"get_task\",\"arguments\":{\"taskId\":\"" + TASK_ID + "\"}}}");

        assertTrue(body.contains("isError\":true"), body);
        assertTrue(body.contains("Task not found"), body);
    }
}
