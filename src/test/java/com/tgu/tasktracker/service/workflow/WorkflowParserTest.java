package com.tgu.tasktracker.service.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.type.TaskStatus;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Класс WorkflowParser")
class WorkflowParserTest {

    private static WorkflowConfig defaults() {
        return new WorkflowConfig("pi", 10, Duration.ofMinutes(30), Duration.ofMinutes(5), new AppProperties.Hooks(), java.util.EnumSet.of(TaskStatus.BACKLOG, TaskStatus.ANALYSE, TaskStatus.IN_PROGRESS),
                new RetryPolicy(3, Duration.ofMinutes(1), Duration.ofMinutes(10)), "default {{task.key}}",
                "review {{task.key}}", 10, null, null);
    }

    @Test
    @DisplayName("Корневой WORKFLOW.md репозитория валиден и подставляется")
    void testRepositoryWorkflowFileIsValid() throws IOException {
        String text = Files.readString(Path.of("WORKFLOW.md"), StandardCharsets.UTF_8);

        WorkflowConfig config = WorkflowParser.parse(text, defaults());

        String prompt = WorkflowParser.render(config.promptTemplate(), Map.of(
                "task", Map.of("id", "1", "key", "TEAM-1", "title", "t", "description", "d"), "guidePath", "/g.md"));
        assertTrue(prompt.contains("TEAM-1"));
    }

    @Nested
    @DisplayName("Разбор файла")
    class Parse {

        @Test
        @DisplayName("Полный файл")
        void testOkFullFile() {
            String text = """
                    ---
                    default-agent: claude
                    max-concurrent: 3
                    idle-timeout: PT10M
                    hook-timeout: 2m
                    hooks:
                      after-create: [git, clone, x, "."]
                      before-run: [echo, a]
                      after-run: [echo, b]
                      before-remove: [echo, c]
                    ---
                    Задача {{task.key}}
                    """;

            WorkflowConfig config = WorkflowParser.parse(text, defaults());

            assertEquals("claude", config.defaultAgent());
            assertEquals(3, config.maxConcurrent());
            assertEquals(Duration.ofMinutes(10), config.idleTimeout());
            assertEquals(Duration.ofMinutes(2), config.hookTimeout());
            assertEquals(List.of("git", "clone", "x", "."), config.hooks().getAfterCreate());
            assertEquals(List.of("echo", "a"), config.hooks().getBeforeRun());
            assertEquals(List.of("echo", "b"), config.hooks().getAfterRun());
            assertEquals(List.of("echo", "c"), config.hooks().getBeforeRemove());
            assertEquals("Задача {{task.key}}", config.promptTemplate());
        }

        @Test
        @DisplayName("Отсутствующие ключи берутся из значений по умолчанию")
        void testDefaultsWhenKeysAbsent() {
            WorkflowConfig config = WorkflowParser.parse("---\n---\nтело", defaults());

            assertEquals("pi", config.defaultAgent());
            assertEquals(10, config.maxConcurrent());
            assertEquals(Duration.ofMinutes(30), config.idleTimeout());
            assertEquals(Duration.ofMinutes(5), config.hookTimeout());
            assertEquals("тело", config.promptTemplate());
        }

        @Test
        @DisplayName("Пустое тело оставляет шаблон по умолчанию")
        void testEmptyBodyKeepsDefaultTemplate() {
            WorkflowConfig config = WorkflowParser.parse("---\nmax-concurrent: 2\n---\n", defaults());

            assertEquals(2, config.maxConcurrent());
            assertEquals("default {{task.key}}", config.promptTemplate());
        }

        @Test
        @DisplayName("Без front matter весь файл — шаблон")
        void testNoFrontMatterTreatsAllAsBody() {
            WorkflowConfig config = WorkflowParser.parse("Просто {{task.id}}", defaults());

            assertEquals("Просто {{task.id}}", config.promptTemplate());
            assertEquals(10, config.maxConcurrent());
        }

        @Test
        @DisplayName("BOM и CRLF")
        void testBomAndCrlf() {
            WorkflowConfig config = WorkflowParser.parse("\uFEFF---\r\nmax-concurrent: 4\r\n---\r\nстрока1\r\nстрока2\r\n",
                    defaults());

            assertEquals(4, config.maxConcurrent());
            assertEquals("строка1\nстрока2", config.promptTemplate());
        }

        @Test
        @DisplayName("Неизвестный ключ — ошибка")
        void testUnknownKeyFails() {
            assertThrows(WorkflowException.class, () -> WorkflowParser.parse("---\nfoo: 1\n---\nx", defaults()));
        }

        @Test
        @DisplayName("Неизвестный ключ хуков — ошибка")
        void testUnknownHookKeyFails() {
            assertThrows(WorkflowException.class,
                    () -> WorkflowParser.parse("---\nhooks:\n  on-fire: [a]\n---\nx", defaults()));
        }

        @Test
        @DisplayName("Некорректная длительность — ошибка")
        void testBadDurationFails() {
            assertThrows(WorkflowException.class,
                    () -> WorkflowParser.parse("---\nidle-timeout: когда-нибудь\n---\nx", defaults()));
        }

        @Test
        @DisplayName("Неположительные лимиты — ошибка")
        void testNonPositiveLimitsFail() {
            assertThrows(WorkflowException.class,
                    () -> WorkflowParser.parse("---\nmax-concurrent: 0\n---\nx", defaults()));
            assertThrows(WorkflowException.class,
                    () -> WorkflowParser.parse("---\nidle-timeout: PT0S\n---\nx", defaults()));
            assertThrows(WorkflowException.class,
                    () -> WorkflowParser.parse("---\nhook-timeout: -5m\n---\nx", defaults()));
        }

        @Test
        @DisplayName("Нет закрывающего разделителя — ошибка")
        void testMissingClosingDelimiterFails() {
            assertThrows(WorkflowException.class, () -> WorkflowParser.parse("---\nmax-concurrent: 2\nтело", defaults()));
        }

        @Test
        @DisplayName("Ошибка синтаксиса шаблона обнаруживается при разборе")
        void testBrokenTemplateFails() {
            assertThrows(WorkflowException.class, () -> WorkflowParser.parse("---\n---\n{{#task.key}} без закрытия", defaults()));
        }
    }

    @Nested
    @DisplayName("Подстановка в шаблон")
    class Render {

        @Test
        @DisplayName("Неизвестная переменная — ошибка")
        void testRenderStrictUnknownVariableFails() {
            assertThrows(WorkflowException.class,
                    () -> WorkflowParser.render("{{task.nope}}", Map.of("task", Map.of("key", "A-1"))));
        }

        @Test
        @DisplayName("Значения вставляются без экранирования и повторной интерполяции")
        void testRenderNoEscaping() {
            String result = WorkflowParser.render("[{{task.title}}]", Map.of("task", Map.of("title", "<a> & {{x}}")));

            assertEquals("[<a> & {{x}}]", result);
        }
    }

    @Nested
    @DisplayName("Активные статусы")
    class ActiveStatuses {

        @Test
        @DisplayName("Нет ключа — значения по умолчанию")
        void testActiveStatusesDefault() {
            WorkflowConfig config = WorkflowParser.parse("---\nmax-concurrent: 2\n---\n", defaults());

            assertEquals(defaults().activeStatuses(), config.activeStatuses());
        }

        @Test
        @DisplayName("Список из файла")
        void testActiveStatusesParsed() {
            WorkflowConfig config = WorkflowParser.parse("---\nactive-statuses: [BACKLOG, ANALYSE]\n---\n", defaults());

            assertEquals(java.util.Set.of(TaskStatus.BACKLOG, TaskStatus.ANALYSE), config.activeStatuses());
        }

        @Test
        @DisplayName("Неизвестный статус — ошибка")
        void testActiveStatusesUnknownFails() {
            WorkflowException e = assertThrows(WorkflowException.class,
                    () -> WorkflowParser.parse("---\nactive-statuses: [TODO]\n---\n", defaults()));

            assertTrue(e.getMessage().contains("TODO"));
        }

        @Test
        @DisplayName("Пустой список — ошибка")
        void testActiveStatusesEmptyFails() {
            assertThrows(WorkflowException.class,
                    () -> WorkflowParser.parse("---\nactive-statuses: []\n---\n", defaults()));
        }

        @Test
        @DisplayName("Не список — ошибка")
        void testActiveStatusesNotListFails() {
            assertThrows(WorkflowException.class,
                    () -> WorkflowParser.parse("---\nactive-statuses: BACKLOG\n---\n", defaults()));
        }
    }

    @Nested
    @DisplayName("Настройки проверки review")
    class Review {

        @Test
        @DisplayName("Ключи review-prompt, review-agent, review-model и review.max-rounds читаются")
        void testReviewKeysParsed() {
            WorkflowConfig config = WorkflowParser.parse("---\nreview-prompt: \"Проверь {{task.key}}\"\n"
                    + "review-agent: claude\nreview-model: anthropic/x\nreview:\n  max-rounds: 5\n---\nЗадача {{task.key}}", defaults());

            assertEquals("Проверь {{task.key}}", config.reviewPromptTemplate());
            assertEquals("claude", config.reviewAgent());
            assertEquals("anthropic/x", config.reviewModel());
            assertEquals(5, config.reviewMaxRounds());
        }

        @Test
        @DisplayName("Без ключей проверки — значения по умолчанию")
        void testReviewDefaults() {
            WorkflowConfig config = WorkflowParser.parse("---\nmax-concurrent: 2\n---\nЗадача {{task.key}}", defaults());

            assertEquals("review {{task.key}}", config.reviewPromptTemplate());
            assertEquals(10, config.reviewMaxRounds());
            assertNull(config.reviewAgent());
        }

        @Test
        @DisplayName("Ошибки: max-rounds не положительное, чужой ключ в review, сломанный шаблон review-prompt")
        void testReviewErrors() {
            assertThrows(WorkflowException.class,
                    () -> WorkflowParser.parse("---\nreview:\n  max-rounds: 0\n---\nЗадача", defaults()));
            assertThrows(WorkflowException.class,
                    () -> WorkflowParser.parse("---\nreview:\n  foo: 1\n---\nЗадача", defaults()));
            assertThrows(WorkflowException.class,
                    () -> WorkflowParser.parse("---\nreview-prompt: \"{{#a}}\"\n---\nЗадача", defaults()));
        }
    }

    @Nested
    @DisplayName("Политика повторов retry")
    class Retry {

        private String file(String retry) {
            return "---\nretry:\n" + retry + "\n---\nЗадача {{task.key}}\n";
        }

        @Test
        @DisplayName("Полная политика из файла")
        void testOkFull() {
            WorkflowConfig config = WorkflowParser.parse(
                    file("  max-attempts: 5\n  backoff: PT30S\n  max-backoff: PT5M"), defaults());

            assertEquals(new RetryPolicy(5, Duration.ofSeconds(30), Duration.ofMinutes(5)), config.retry());
        }

        @Test
        @DisplayName("Без ключа retry — значения по умолчанию")
        void testOkDefaults() {
            WorkflowConfig config = WorkflowParser.parse("---\nmax-concurrent: 2\n---\nЗадача {{task.key}}", defaults());

            assertEquals(defaults().retry(), config.retry());
        }

        @Test
        @DisplayName("Частично заданный retry дополняется умолчаниями")
        void testOkPartial() {
            WorkflowConfig config = WorkflowParser.parse(file("  max-attempts: 1"), defaults());

            assertEquals(new RetryPolicy(1, Duration.ofMinutes(1), Duration.ofMinutes(10)), config.retry());
        }

        @Test
        @DisplayName("Ошибки: нулевой и нецелый max-attempts, отрицательная пауза, max-backoff меньше backoff, чужой ключ, не словарь")
        void testErrors() {
            assertThrows(WorkflowException.class, () -> WorkflowParser.parse(file("  max-attempts: 0"), defaults()));
            assertThrows(WorkflowException.class, () -> WorkflowParser.parse(file("  max-attempts: x"), defaults()));
            assertThrows(WorkflowException.class, () -> WorkflowParser.parse(file("  backoff: -1s"), defaults()));
            assertThrows(WorkflowException.class,
                    () -> WorkflowParser.parse(file("  backoff: PT1M\n  max-backoff: PT10S"), defaults()));
            assertThrows(WorkflowException.class, () -> WorkflowParser.parse(file("  foo: 1"), defaults()));
            assertThrows(WorkflowException.class,
                    () -> WorkflowParser.parse("---\nretry: 5\n---\nЗадача {{task.key}}", defaults()));
        }
    }
}
