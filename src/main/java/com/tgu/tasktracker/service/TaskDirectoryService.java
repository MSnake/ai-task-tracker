package com.tgu.tasktracker.service;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.service.workflow.WorkflowService;
import com.tgu.tasktracker.utils.TaskKeyUtils;
import com.tgu.tasktracker.utils.validator.WorkspaceValidator;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Каталог задачи, в котором работает агент: {@code <root>/<КОД>/<КОД>-<НОМЕР>}. Каталог создаётся пустым; наполнение кодом
 * и прочая подготовка выполняются хуками из {@code app.agent.task-dir.hooks} (команды без shell).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TaskDirectoryService {

    private static final String PLACEHOLDER_KEY = "{taskKey}";
    private static final String PLACEHOLDER_CODE = "{workspaceCode}";
    private static final String PLACEHOLDER_DIRECTORY = "{directory}";

    private final AppProperties properties;
    private final AgentProcessStarter starter;
    private final WorkflowService workflowService;

    /**
     * Путь каталога {@code root/КОД/КОД-НОМЕР}; код области должен соответствовать формату, путь обязан остаться внутри корня,
     * иначе {@link ValidationException}.
     */
    public static Path resolve(Path root, String workspaceCode, long number) {
        if (Objects.isNull(workspaceCode) || !workspaceCode.matches(WorkspaceValidator.CODE_PATTERN)) {
            throw new ValidationException("Invalid workspace code for task directory: " + workspaceCode,
                    "Некорректный код рабочей области: каталог задачи не создаётся");
        }
        Path base = root.toAbsolutePath().normalize();
        Path directory = base.resolve(workspaceCode).resolve(TaskKeyUtils.format(workspaceCode, number)).normalize();
        if (!directory.startsWith(base)) {
            throw new ValidationException("Task directory escapes the root: " + directory,
                    "Каталог задачи выходит за пределы корня каталогов задач");
        }
        return directory;
    }

    /**
     * Путь каталога задачи по настройкам.
     */
    public Path pathFor(TaskEntity task) {
        if (Objects.isNull(task.getNumber())) {
            throw new ValidationException("Task has no number: " + task.getId(), "У задачи нет номера в рабочей области");
        }
        return resolve(Path.of(properties.getAgent().getTaskDir().getRoot()), task.getWorkspaceCode(), task.getNumber());
    }

    /**
     * Готовит каталог к запуску агента: создаёт его (и выполняет {@code after_create}) при необходимости и выполняет
     * {@code before_run}. Сбой {@code after_create} удаляет каталог.
     */
    public Mono<Path> prepare(TaskEntity task) {
        return Mono.fromCallable(() -> {
            Path directory = pathFor(task);
            boolean created = !Files.isDirectory(directory);
            Files.createDirectories(directory);
            if (created) {
                try {
                    runHook("after_create", workflowService.current().hooks().getAfterCreate(), task, directory);
                } catch (IOException | RuntimeException e) {
                    deleteQuietly(directory);
                    throw e;
                }
            }
            copyTemplate(directory);
            runHook("before_run", workflowService.current().hooks().getBeforeRun(), task, directory);
            return directory;
        }).subscribeOn(Schedulers.boundedElastic())
                .onErrorMap(IOException.class, e -> new ImpossibleOperationException(
                        "Cannot prepare task directory for " + keyOf(task) + ": " + e.getMessage(),
                        "Не удалось подготовить каталог задачи " + keyOf(task) + ": хук завершился с ошибкой"))
                .doOnSuccess(directory -> log.info("Каталог задачи {} готов: {}", keyOf(task), directory));
    }

    /**
     * Выполняет {@code after_run}; сбой логируется и не пробрасывается. Если каталога нет, ничего не делает.
     */
    public Mono<Void> afterRun(TaskEntity task) {
        return Mono.<Void>fromRunnable(() -> {
            Path directory = pathFor(task);
            if (!Files.isDirectory(directory)) {
                return;
            }
            try {
                runHook("after_run", workflowService.currentLenient().hooks().getAfterRun(), task, directory);
            } catch (IOException e) {
                log.warn("Хук after_run задачи {} завершился с ошибкой: {}", keyOf(task), e.getMessage());
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * Выполняет {@code before_remove} (сбой логируется) и удаляет каталог со всем содержимым; отсутствие каталога — не ошибка.
     */
    public Mono<Void> remove(TaskEntity task) {
        return Mono.<Void>fromRunnable(() -> {
            Path directory = pathFor(task);
            if (!Files.isDirectory(directory)) {
                return;
            }
            try {
                runHook("before_remove", workflowService.currentLenient().hooks().getBeforeRemove(), task, directory);
            } catch (IOException e) {
                log.warn("Хук before_remove задачи {} завершился с ошибкой: {}", keyOf(task), e.getMessage());
            }
            try {
                deleteRecursively(directory);
                log.info("Удалён каталог задачи {}: {}", keyOf(task), directory);
            } catch (IOException e) {
                log.warn("Не удалось удалить каталог задачи {}: {}", keyOf(task), e.getMessage());
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * Копирует файлы шаблона ({@code app.agent.task-dir.template-dir}) в каталог задачи, не перезаписывая существующие.
     * Выполняется после {@code after_create}, чтобы хук (например, {@code git clone}) видел пустой каталог.
     */
    private void copyTemplate(Path directory) throws IOException {
        String templateDir = properties.getAgent().getTaskDir().getTemplateDir();
        if (Objects.isNull(templateDir) || templateDir.isBlank()) {
            return;
        }
        Path source = Path.of(templateDir).toAbsolutePath().normalize();
        if (!Files.isDirectory(source)) {
            log.warn("Каталог шаблона {} не найден: файлы агенту не копируются", source);
            return;
        }
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Files.createDirectories(directory.resolve(source.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Path target = directory.resolve(source.relativize(file).toString());
                if (!Files.exists(target)) {
                    Files.copy(file, target);
                }
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private void runHook(String name, List<String> command, TaskEntity task, Path directory) throws IOException {
        if (Objects.isNull(command) || command.isEmpty()) {
            return;
        }
        String key = keyOf(task);
        List<String> resolved = command.stream()
                .map(part -> part.replace(PLACEHOLDER_KEY, key)
                        .replace(PLACEHOLDER_CODE, task.getWorkspaceCode())
                        .replace(PLACEHOLDER_DIRECTORY, directory.toString()))
                .toList();
        log.info("Хук {} задачи {}: {}", name, key, resolved.get(0));
        starter.execute(resolved, directory, Map.of("TASK_KEY", key, "WORKSPACE_CODE", task.getWorkspaceCode()),
                workflowService.currentLenient().hookTimeout());
    }

    private String keyOf(TaskEntity task) {
        return TaskKeyUtils.format(task.getWorkspaceCode(), task.getNumber());
    }

    private void deleteQuietly(Path directory) {
        try {
            deleteRecursively(directory);
        } catch (IOException e) {
            log.warn("Не удалось удалить каталог {}: {}", directory, e.getMessage());
        }
    }

    /**
     * Рекурсивное удаление; файлы только для чтения (например, объекты git) предварительно делаются записываемыми.
     */
    private void deleteRecursively(Path directory) throws IOException {
        Files.walkFileTree(directory, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                file.toFile().setWritable(true);
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
