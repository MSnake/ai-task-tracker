package com.tgu.tasktracker.service.workflow;

import static com.tgu.tasktracker.TestHelper.createTestTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.util.List;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunKind;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Класс WorkflowService")
class WorkflowServiceTest {

    @TempDir
    Path dir;

    private final AppProperties properties = new AppProperties();
    private Path file;
    private WorkflowService service;
    private long tick;

    @BeforeEach
    void setUp() {
        file = dir.resolve("WORKFLOW.md");
        properties.getAgent().setWorkflowFile(file.toString());
        service = new WorkflowService(properties);
    }

    private void write(String text) throws IOException {
        Files.writeString(file, text, StandardCharsets.UTF_8);
        Files.setLastModifiedTime(file, FileTime.fromMillis(1_700_000_000_000L + (tick += 1000)));
    }

    @Test
    @DisplayName("Задание по типу запуска: WORK — шаблон исполнителя, REVIEW — шаблон проверки")
    void testRenderByKind() throws IOException {
        write("---\nreview-prompt: \"Проверь {{task.key}}\"\n---\nСделай {{task.key}}");
        TaskEntity task = createTestTask(TaskStatus.CHECKING);

        assertEquals("Сделай TEAM-1", service.render(task, AgentRunKind.WORK));
        assertEquals("Проверь TEAM-1", service.render(task, AgentRunKind.REVIEW));
        assertEquals("Сделай TEAM-1", service.render(task));
    }

    @Test
    @DisplayName("Нет файла: настройки проверки из application.yml")
    void testReviewDefaultsFromProperties() {
        properties.getAgent().setReviewPrompt("Проверка {{task.key}}");
        properties.getAgent().getReview().setMaxRounds(4);

        WorkflowConfig config = service.current();

        assertEquals("Проверка {{task.key}}", config.reviewPromptTemplate());
        assertEquals(4, config.reviewMaxRounds());
    }

    @Test
    @DisplayName("Нет файла: значения из application.yml")
    void testNoFileUsesProperties() {
        properties.getAgent().setMaxConcurrent(7);

        WorkflowConfig config = service.current();

        assertEquals(7, config.maxConcurrent());
        assertEquals(properties.getAgent().getIdleTimeout(), config.idleTimeout());
        assertEquals(properties.getAgent().getTaskPrompt(), config.promptTemplate());
        assertEquals(WorkflowService.DEFAULT_ACTIVE_STATUSES, config.activeStatuses());
        assertTrue(service.lastError().isEmpty());
    }

    @Test
    @DisplayName("Файл читается")
    void testLoadsFile() throws IOException {
        write("---\nmax-concurrent: 2\nhooks:\n  before-run: [echo, hi]\n---\nПривет {{task.key}}");

        WorkflowConfig config = service.current();

        assertEquals(2, config.maxConcurrent());
        assertEquals(List.of("echo", "hi"), config.hooks().getBeforeRun());
        assertEquals("Привет {{task.key}}", config.promptTemplate());
        assertEquals(WorkflowService.DEFAULT_ACTIVE_STATUSES, config.activeStatuses());
    }

    @Test
    @DisplayName("Изменение файла перечитывается без перезапуска")
    void testReloadOnChange() throws IOException {
        write("---\nmax-concurrent: 2\n---\nа");
        assertEquals(2, service.current().maxConcurrent());

        write("---\nmax-concurrent: 5\n---\nб");

        assertEquals(5, service.current().maxConcurrent());
        assertEquals("б", service.current().promptTemplate());
    }

    @Test
    @DisplayName("Невалидный файл при старте отклоняет запуск")
    void testInvalidAtStartRejects() throws IOException {
        write("---\nfoo: 1\n---\nx");

        ImpossibleOperationException e = assertThrows(ImpossibleOperationException.class, service::current);

        assertTrue(e.getUserMessage().contains("foo"));
        assertTrue(service.lastError().isPresent());
    }

    @Test
    @DisplayName("Невалидный файл при перезагрузке оставляет последнюю рабочую версию")
    void testInvalidOnReloadKeepsLastGood() throws IOException {
        write("---\nmax-concurrent: 2\n---\nх");
        assertEquals(2, service.current().maxConcurrent());

        write("---\nmax-concurrent: 0\n---\nх");

        assertEquals(2, service.current().maxConcurrent());
        assertTrue(service.lastError().isPresent());

        write("---\nmax-concurrent: 3\n---\nх");

        assertEquals(3, service.current().maxConcurrent());
        assertFalse(service.lastError().isPresent());
    }

    @Test
    @DisplayName("Удалённый файл возвращает значения application.yml")
    void testFileDeletedFallsBackToProperties() throws IOException {
        write("---\nmax-concurrent: 2\n---\nх");
        assertEquals(2, service.current().maxConcurrent());

        Files.delete(file);

        assertEquals(properties.getAgent().getMaxConcurrent(), service.current().maxConcurrent());
    }

    @Test
    @DisplayName("Шаблон получает поля задачи")
    void testRenderTaskFields() throws IOException {
        write("---\n---\n{{task.key}}|{{task.id}}|{{task.title}}|{{task.description}}|{{guidePath}}");
        TaskEntity task = createTestTask(TaskStatus.IN_PROGRESS);

        String prompt = service.render(task);

        assertEquals("TEAM-1|" + task.getId() + "|Подготовить отчёт|Собрать метрики|"
                + Path.of(properties.getAgent().getGuidePath()).toAbsolutePath(), prompt);
    }

    @Test
    @DisplayName("Пустое описание задачи подставляется пустой строкой")
    void testRenderNullDescription() throws IOException {
        write("---\n---\n[{{task.description}}]");
        TaskEntity task = createTestTask(TaskStatus.IN_PROGRESS);
        task.setDescription(null);

        assertEquals("[]", service.render(task));
    }

    @Test
    @DisplayName("Шаблон по умолчанию из application.yml подставляется")
    void testDefaultPromptRenders() {
        TaskEntity task = createTestTask(TaskStatus.IN_PROGRESS);

        String prompt = service.render(task);

        assertTrue(prompt.contains("TEAM-1"));
        assertTrue(prompt.contains(task.getId().toString()));
        assertEquals(Duration.ofMinutes(30), service.current().idleTimeout());
    }

    @Test
    @DisplayName("Мягкое чтение при невалидном файле без рабочей версии возвращает значения application.yml")
    void testLenientFallsBackToProperties() throws IOException {
        write("---\nfoo: 1\n---\nx");
        properties.getAgent().setMaxConcurrent(6);

        assertEquals(6, service.currentLenient().maxConcurrent());
        assertTrue(service.lastError().isPresent());
    }
}
