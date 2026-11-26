package com.tgu.tasktracker.service;

import static com.tgu.tasktracker.TestHelper.RUN_ID;
import static com.tgu.tasktracker.TestHelper.createTestRun;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("Класс AgentLogService")
class AgentLogServiceTest {

    private final AgentRunEntityService runService = mock(AgentRunEntityService.class);
    private final AppProperties properties = new AppProperties();
    private AgentLogService service;

    @TempDir
    Path dir;

    @BeforeEach
    void setUp() {
        service = new AgentLogService(runService, properties);
    }

    private Path logFor(String content) throws IOException {
        Path file = dir.resolve("agent.log");
        Files.writeString(file, content, StandardCharsets.UTF_8);
        AgentRunEntity run = createTestRun(AgentRunStatus.RUNNING, true);
        run.setLogFile(file.toString());
        when(runService.getById(RUN_ID)).thenReturn(Mono.just(run));
        return file;
    }

    @Test
    @DisplayName("Маленький лог возвращается целиком")
    void testWholeFile() throws IOException {
        logFor("строка 1\nстрока 2\n");

        StepVerifier.create(service.readTail(RUN_ID, 1)).expectNext("строка 1\nстрока 2\n").verifyComplete();
    }

    @Test
    @DisplayName("Большой лог режется до хвоста tail КБ и не начинается с обрезанного символа")
    void testTailCutOnCharacterBoundary() throws IOException {
        logFor("я".repeat(1500) + "\nконец");

        StepVerifier.create(service.readTail(RUN_ID, 1))
                .assertNext(text -> {
                    assertTrue(text.getBytes(StandardCharsets.UTF_8).length <= 1024);
                    assertTrue(text.endsWith("\nконец"));
                    assertFalse(text.contains("\uFFFD"));
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("Без tail берётся размер из app.agent.log-tail-kb")
    void testDefaultTail() throws IOException {
        properties.getAgent().setLogTailKb(1);
        logFor("a".repeat(3000));

        StepVerifier.create(service.readTail(RUN_ID, null))
                .assertNext(text -> assertEquals(1024, text.length()))
                .verifyComplete();
    }

    @Test
    @DisplayName("Файла лога нет -> пустая строка, а не ошибка")
    void testMissingFile() {
        AgentRunEntity run = createTestRun(AgentRunStatus.RUNNING, true);
        run.setLogFile(dir.resolve("absent.log").toString());
        when(runService.getById(RUN_ID)).thenReturn(Mono.just(run));

        StepVerifier.create(service.readTail(RUN_ID, 10)).expectNext("").verifyComplete();
    }

    @Test
    @DisplayName("tail вне диапазона 1..2048 -> ValidationException")
    void testInvalidTail() {
        StepVerifier.create(service.readTail(RUN_ID, 0)).expectError(ValidationException.class).verify();
        StepVerifier.create(service.readTail(RUN_ID, 2049)).expectError(ValidationException.class).verify();
        StepVerifier.create(service.readTail(RUN_ID, -5)).expectError(ValidationException.class).verify();
    }
}
