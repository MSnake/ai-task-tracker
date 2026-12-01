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
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;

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
    private final Clock clock = mock(Clock.class);
    private AgentLogLineTimestamps timestamps;
    private AgentLogService service;

    @TempDir
    Path dir;

    @BeforeEach
    void setUp() {
        timestamps = new AgentLogLineTimestamps(clock);
        service = new AgentLogService(runService, properties, timestamps);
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

    private void enablePiJsonFormat() {
        properties.getAgent().getProfiles().stream().filter(p -> p.getId().equals("pi")).findFirst()
                .orElseThrow().setLogFormat(AppProperties.LogFormat.PI_JSON);
    }

    private Path logForAgent(String content, String agentId, boolean active) throws IOException {
        Path file = dir.resolve("agent.log");
        Files.writeString(file, content, StandardCharsets.UTF_8);
        AgentRunEntity run = createTestRun(AgentRunStatus.RUNNING, active);
        run.setAgentId(agentId);
        run.setLogFile(file.toString());
        when(runService.getById(RUN_ID)).thenReturn(Mono.just(run));
        return file;
    }

    @Test
    @DisplayName("Профиль PI_JSON: лог превращается в читаемые строки со временем первого наблюдения")
    void testPiJsonFormatRendersReadableLines() throws IOException {
        enablePiJsonFormat();
        logForAgent("{\"type\":\"tool_execution_start\",\"toolName\":\"bash\",\"args\":{\"command\":\"ls\"}}",
                "pi", true);
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        when(clock.instant()).thenReturn(now);
        String expectedTime = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
                .withZone(java.time.ZoneId.systemDefault()).format(now);

        StepVerifier.create(service.readTail(RUN_ID, 10))
                .expectNext("[" + expectedTime + "] → bash: ls\n")
                .verifyComplete();
    }

    @Test
    @DisplayName("Повторное чтение не меняет время уже показанной строки")
    void testPiJsonTimeIsStableBetweenReads() throws IOException {
        enablePiJsonFormat();
        logForAgent("{\"type\":\"tool_execution_start\",\"toolName\":\"bash\",\"args\":{\"command\":\"ls\"}}",
                "pi", true);
        Instant t1 = Instant.parse("2026-12-01T10:00:00Z");
        Instant t2 = Instant.parse("2026-12-01T10:00:05Z");
        when(clock.instant()).thenReturn(t1);

        String first = service.readTail(RUN_ID, 10).block();
        when(clock.instant()).thenReturn(t2);
        String second = service.readTail(RUN_ID, 10).block();

        assertEquals(first, second);
    }

    @Test
    @DisplayName("Профиль TEXT или отсутствующий агент — лог отдаётся как есть, без разбора")
    void testUnknownOrTextProfileKeepsRawLog() throws IOException {
        logForAgent("{\"type\":\"tool_execution_start\"}", "no-such-agent", true);

        StepVerifier.create(service.readTail(RUN_ID, 10))
                .expectNext("{\"type\":\"tool_execution_start\"}")
                .verifyComplete();
    }

    @Test
    @DisplayName("PI_JSON: активный запуск с недописанным многобайтовым UTF-8 символом в конце файла не падает ошибкой")
    void testPiJsonToleratesTruncatedMultibyteTail() throws IOException {
        enablePiJsonFormat();
        Path file = dir.resolve("agent.log");
        byte[] line = ("{\"type\":\"tool_execution_start\",\"toolName\":\"bash\",\"args\":{\"command\":\"ls\"}}\n")
                .getBytes(StandardCharsets.UTF_8);
        byte[] partialCyrillic = Arrays.copyOf("привет".getBytes(StandardCharsets.UTF_8), 1);
        byte[] content = new byte[line.length + partialCyrillic.length];
        System.arraycopy(line, 0, content, 0, line.length);
        System.arraycopy(partialCyrillic, 0, content, line.length, partialCyrillic.length);
        Files.write(file, content);
        AgentRunEntity run = createTestRun(AgentRunStatus.RUNNING, true);
        run.setAgentId("pi");
        run.setLogFile(file.toString());
        when(runService.getById(RUN_ID)).thenReturn(Mono.just(run));
        when(clock.instant()).thenReturn(Instant.parse("2026-12-01T10:00:00Z"));

        StepVerifier.create(service.readTail(RUN_ID, 10)).expectNextCount(1).verifyComplete();
    }

    @Test
    @DisplayName("Завершённый запуск PI_JSON: кэш времени для него освобождается")
    void testPiJsonEvictsTimestampsWhenRunFinished() throws IOException {
        enablePiJsonFormat();
        logForAgent("{\"type\":\"tool_execution_start\",\"toolName\":\"bash\",\"args\":{\"command\":\"ls\"}}",
                "pi", false);
        Instant t1 = Instant.parse("2026-12-01T10:00:00Z");
        Instant t2 = Instant.parse("2026-12-01T10:00:05Z");
        when(clock.instant()).thenReturn(t1);

        service.readTail(RUN_ID, 10).block();
        when(clock.instant()).thenReturn(t2);

        assertEquals(t2, timestamps.firstSeen(RUN_ID, 0));
    }
}
