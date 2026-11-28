package com.tgu.tasktracker.service;

import static com.tgu.tasktracker.TestHelper.createTestTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.service.workflow.WorkflowService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import reactor.test.StepVerifier;

@DisplayName("Класс TaskDirectoryService")
class TaskDirectoryServiceTest {

    @TempDir
    Path root;

    private final AgentProcessStarter starter = mock(AgentProcessStarter.class);
    private final AppProperties properties = new AppProperties();
    private TaskDirectoryService service;

    @BeforeEach
    void setUp() throws IOException {
        properties.getAgent().getTaskDir().setRoot(root.toString());
        when(starter.execute(any(), any(), any(), any())).thenReturn("");
        properties.getAgent().setWorkflowFile(root.resolve("no-such-workflow.md").toString());
        service = new TaskDirectoryService(properties, starter, new WorkflowService(properties));
    }

    private AppProperties.Hooks hooks() {
        return properties.getAgent().getTaskDir().getHooks();
    }

    private TaskEntity task() {
        return createTestTask(TaskStatus.IN_PROGRESS);
    }

    @Nested
    @DisplayName("Путь каталога")
    class Resolve {

        @Test
        @DisplayName("root/КОД/КОД-НОМЕР")
        void testOk() {
            assertEquals(root.toAbsolutePath().normalize().resolve("TEAM").resolve("TEAM-1"),
                    TaskDirectoryService.resolve(root, "TEAM", 1));
        }

        @Test
        @DisplayName("Повреждённый код с выходом за корень отклоняется")
        void testTraversal() {
            assertThrows(ValidationException.class, () -> TaskDirectoryService.resolve(root, "..", 1));
            assertThrows(ValidationException.class, () -> TaskDirectoryService.resolve(root, "../x", 1));
            assertThrows(ValidationException.class, () -> TaskDirectoryService.resolve(root, "A/B", 1));
            assertThrows(ValidationException.class, () -> TaskDirectoryService.resolve(root, "A\\B", 1));
            assertThrows(ValidationException.class, () -> TaskDirectoryService.resolve(root, null, 1));
        }

        @Test
        @DisplayName("pathFor берёт корень из настроек и код/номер из задачи")
        void testPathFor() {
            assertEquals(TaskDirectoryService.resolve(root, "TEAM", 1), service.pathFor(task()));
        }
    }

    @Nested
    @DisplayName("Подготовка каталога")
    class Prepare {

        @Test
        @DisplayName("Создаёт каталог и выполняет after_create и before_run с подстановками и окружением")
        void testCreate() throws IOException {
            hooks().setAfterCreate(List.of("clone.sh", "{taskKey}", "{workspaceCode}", "{directory}"));
            hooks().setBeforeRun(List.of("prepare.sh", "{taskKey}"));

            Path dir = service.prepare(task()).block();

            assertTrue(Files.isDirectory(dir));
            assertEquals(service.pathFor(task()), dir);
            ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
            ArgumentCaptor<Map<String, String>> env = ArgumentCaptor.forClass(Map.class);
            verify(starter, times(2)).execute(command.capture(), eq(dir), env.capture(), eq(Duration.ofMinutes(5)));
            assertEquals(List.of("clone.sh", "TEAM-1", "TEAM", dir.toString()), command.getAllValues().get(0));
            assertEquals("TEAM-1", env.getAllValues().get(0).get("TASK_KEY"));
            assertEquals("TEAM", env.getAllValues().get(0).get("WORKSPACE_CODE"));
            assertEquals(List.of("prepare.sh", "TEAM-1"), command.getAllValues().get(1));
        }

        @Test
        @DisplayName("Хуки и таймаут берутся из WORKFLOW.md")
        void testHooksFromWorkflowFile() throws IOException {
            Path workflow = root.resolve("WORKFLOW.md");
            Files.writeString(workflow, "---\nhook-timeout: PT1M\nhooks:\n  before-run: [from-file, \"{taskKey}\"]\n---\n");
            properties.getAgent().setWorkflowFile(workflow.toString());

            Path dir = service.prepare(task()).block();

            verify(starter).execute(eq(List.of("from-file", "TEAM-1")), eq(dir), any(), eq(Duration.ofMinutes(1)));
        }

        @Test
        @DisplayName("Повторная подготовка не повторяет after_create, но повторяет before_run")
        void testReuse() throws IOException {
            hooks().setAfterCreate(List.of("create"));
            hooks().setBeforeRun(List.of("run"));

            service.prepare(task()).block();
            service.prepare(task()).block();

            verify(starter, times(1)).execute(eq(List.of("create")), any(), any(), any());
            verify(starter, times(2)).execute(eq(List.of("run")), any(), any(), any());
        }

        @Test
        @DisplayName("Без хуков процессы не запускаются")
        void testNoHooks() throws IOException {
            Path dir = service.prepare(task()).block();

            assertTrue(Files.isDirectory(dir));
            verify(starter, never()).execute(any(), any(), any(), any());
        }

        @Test
        @DisplayName("Сбой after_create удаляет каталог и даёт ImpossibleOperationException")
        void testAfterCreateFails() throws IOException {
            hooks().setAfterCreate(List.of("clone"));
            when(starter.execute(eq(List.of("clone")), any(), any(), any())).thenThrow(new IOException("exit code 1"));

            StepVerifier.create(service.prepare(task())).expectError(ImpossibleOperationException.class).verify();

            assertFalse(Files.exists(service.pathFor(task())));
        }

        @Test
        @DisplayName("Сбой before_run — ImpossibleOperationException, каталог остаётся")
        void testBeforeRunFails() throws IOException {
            hooks().setBeforeRun(List.of("run"));
            when(starter.execute(eq(List.of("run")), any(), any(), any())).thenThrow(new IOException("timeout"));

            StepVerifier.create(service.prepare(task())).expectError(ImpossibleOperationException.class).verify();

            assertTrue(Files.isDirectory(service.pathFor(task())));
        }

        @Test
        @DisplayName("Повреждённый код области не выводит путь за корень")
        void testTraversal() {
            TaskEntity bad = task();
            bad.setWorkspaceCode("../evil");

            StepVerifier.create(service.prepare(bad)).expectError(ValidationException.class).verify();
        }
    }

    @Nested
    @DisplayName("Шаблон каталога (файлы для агента)")
    class Template {

        @TempDir
        Path template;

        private void givenTemplate() throws IOException {
            Files.writeString(template.resolve("opencode.json"), "{\"mcp\":{}}");
            Files.createDirectories(template.resolve("docs"));
            Files.writeString(template.resolve("docs").resolve("note.md"), "note");
            properties.getAgent().getTaskDir().setTemplateDir(template.toString());
        }

        @Test
        @DisplayName("Файлы шаблона копируются в каталог задачи, вложенные каталоги тоже")
        void testCopied() throws IOException {
            givenTemplate();

            Path dir = service.prepare(task()).block();

            assertEquals("{\"mcp\":{}}", Files.readString(dir.resolve("opencode.json")));
            assertEquals("note", Files.readString(dir.resolve("docs").resolve("note.md")));
        }

        @Test
        @DisplayName("Существующие файлы не перезаписываются; недостающие дозаполняются при повторной подготовке")
        void testNotOverwritten() throws IOException {
            givenTemplate();
            Path dir = service.prepare(task()).block();
            Files.writeString(dir.resolve("opencode.json"), "custom");
            Files.delete(dir.resolve("docs").resolve("note.md"));

            service.prepare(task()).block();

            assertEquals("custom", Files.readString(dir.resolve("opencode.json")));
            assertEquals("note", Files.readString(dir.resolve("docs").resolve("note.md")));
        }

        @Test
        @DisplayName("Шаблон копируется после after_create: хук видит пустой каталог (git clone в непустой не работает)")
        void testAfterCreateSeesEmptyDirectory() throws IOException {
            givenTemplate();
            hooks().setAfterCreate(List.of("clone"));
            when(starter.execute(eq(List.of("clone")), any(), any(), any())).thenAnswer(invocation -> {
                try (var entries = Files.list((Path) invocation.getArgument(1))) {
                    assertEquals(0, entries.count());
                }
                return "";
            });

            Path dir = service.prepare(task()).block();

            assertTrue(Files.exists(dir.resolve("opencode.json")));
        }

        @Test
        @DisplayName("Нет каталога шаблона или он не задан — каталог задачи просто создаётся")
        void testMissingTemplate() throws IOException {
            properties.getAgent().getTaskDir().setTemplateDir(template.resolve("nope").toString());
            assertTrue(Files.isDirectory(service.prepare(task()).block()));

            properties.getAgent().getTaskDir().setTemplateDir("");
            assertTrue(Files.isDirectory(service.prepare(task()).block()));
        }
    }

    @Nested
    @DisplayName("После запуска и очистка")
    class AfterRunAndRemove {

        @Test
        @DisplayName("Сбой after_run не пробрасывается")
        void testAfterRunFails() throws IOException {
            service.prepare(task()).block();
            hooks().setAfterRun(List.of("report"));
            when(starter.execute(eq(List.of("report")), any(), any(), any())).thenThrow(new IOException("boom"));

            StepVerifier.create(service.afterRun(task())).verifyComplete();
        }

        @Test
        @DisplayName("after_run без каталога ничего не запускает")
        void testAfterRunNoDirectory() throws IOException {
            hooks().setAfterRun(List.of("report"));

            StepVerifier.create(service.afterRun(task())).verifyComplete();
            verify(starter, never()).execute(any(), any(), any(), any());
        }

        @Test
        @DisplayName("remove вызывает before_remove и удаляет каталог со вложенными файлами, в том числе только для чтения")
        void testRemove() throws IOException {
            Path dir = service.prepare(task()).block();
            Path nested = Files.createDirectories(dir.resolve("a").resolve("b"));
            Path readonly = Files.writeString(nested.resolve("pack.idx"), "x");
            readonly.toFile().setReadOnly();
            hooks().setBeforeRemove(List.of("cleanup", "{taskKey}"));

            StepVerifier.create(service.remove(task())).verifyComplete();

            assertFalse(Files.exists(dir));
            verify(starter).execute(eq(List.of("cleanup", "TEAM-1")), eq(dir), any(), any());
        }

        @Test
        @DisplayName("remove: сбой before_remove не мешает удалению; отсутствие каталога — не ошибка")
        void testRemoveFailureAndMissing() throws IOException {
            Path dir = service.prepare(task()).block();
            hooks().setBeforeRemove(List.of("cleanup"));
            when(starter.execute(eq(List.of("cleanup")), any(), any(), any())).thenThrow(new IOException("boom"));

            StepVerifier.create(service.remove(task())).verifyComplete();
            assertFalse(Files.exists(dir));

            StepVerifier.create(service.remove(task())).verifyComplete();
        }
    }
}
