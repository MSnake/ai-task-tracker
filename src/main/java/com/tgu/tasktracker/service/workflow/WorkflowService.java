package com.tgu.tasktracker.service.workflow;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunKind;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.utils.TaskKeyUtils;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Политика агентов из {@code WORKFLOW.md} с горячей перезагрузкой. Файл перечитывается, когда меняются его время
 * изменения или размер (проверка при каждом обращении и по таймеру). Нет файла — значения {@code application.yml};
 * невалидный файл при отсутствии рабочей версии отклоняет запуски, при наличии — остаётся последняя рабочая версия.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowService {

    /** Статусы задач, которые диспетчер берёт в работу, если в WORKFLOW.md нет ключа {@code active-statuses}. */
    public static final Set<TaskStatus> DEFAULT_ACTIVE_STATUSES = Set.copyOf(
            EnumSet.of(TaskStatus.BACKLOG, TaskStatus.ANALYSE, TaskStatus.IN_PROGRESS));

    private static final String MISSING = "missing";

    private final AppProperties properties;

    private WorkflowConfig loaded;
    private String stamp = MISSING;
    private String lastError;

    /**
     * Действующая конфигурация.
     *
     * @throws ImpossibleOperationException если файл невалиден и рабочей версии нет
     */
    public synchronized WorkflowConfig current() {
        refresh();
        if (Objects.nonNull(loaded)) {
            return loaded;
        }
        if (Objects.nonNull(lastError)) {
            throw new ImpossibleOperationException("WORKFLOW.md is invalid: " + lastError,
                    "Запуск агентов заблокирован: WORKFLOW.md содержит ошибку: " + lastError);
        }
        return defaults();
    }

    /**
     * Действующая конфигурация без исключения: при невалидном файле без рабочей версии — значения {@code application.yml}.
     * Для действий, которые нельзя блокировать (остановка по простою, очистка каталога).
     */
    public synchronized WorkflowConfig currentLenient() {
        refresh();
        return Objects.nonNull(loaded) ? loaded : defaults();
    }

    /**
     * Последняя ошибка разбора файла; пусто, если текущая версия файла валидна.
     */
    public synchronized Optional<String> lastError() {
        return Optional.ofNullable(lastError);
    }

    /**
     * Задание агенту для задачи по шаблону из файла.
     */
    public String render(TaskEntity task) {
        return render(task, AgentRunKind.WORK);
    }

    /**
     * Задание агенту для задачи: шаблон исполнителя для {@code WORK} и шаблон проверки для {@code REVIEW}.
     */
    public String render(TaskEntity task, AgentRunKind kind) {
        Map<String, Object> taskContext = new HashMap<>();
        taskContext.put("id", task.getId().toString());
        taskContext.put("key", TaskKeyUtils.format(task.getWorkspaceCode(), task.getNumber()));
        taskContext.put("title", Objects.requireNonNullElse(task.getTitle(), ""));
        taskContext.put("description", Objects.requireNonNullElse(task.getDescription(), ""));
        Map<String, Object> context = Map.of("task", taskContext, "guidePath",
                Path.of(properties.getAgent().getGuidePath()).toAbsolutePath().toString());
        WorkflowConfig config = current();
        return WorkflowParser.render(kind == AgentRunKind.REVIEW ? config.reviewPromptTemplate() : config.promptTemplate(), context);
    }

    /**
     * Периодическая проверка изменений файла (ошибки только логируются).
     */
    @Scheduled(fixedDelayString = "${app.agent.watchdog-interval:PT10S}")
    public synchronized void reloadIfChanged() {
        refresh();
    }

    private void refresh() {
        Path file = Path.of(properties.getAgent().getWorkflowFile());
        try {
            if (!Files.isRegularFile(file)) {
                if (!MISSING.equals(stamp)) {
                    log.info("WORKFLOW.md удалён, используются значения application.yml");
                }
                stamp = MISSING;
                loaded = null;
                lastError = null;
                return;
            }
            String newStamp = Files.getLastModifiedTime(file).toMillis() + ":" + Files.size(file);
            if (newStamp.equals(stamp)) {
                return;
            }
            stamp = newStamp;
            try {
                loaded = WorkflowParser.parse(Files.readString(file, StandardCharsets.UTF_8), defaults());
                lastError = null;
                log.info("WORKFLOW.md загружен: {}", file.toAbsolutePath());
            } catch (WorkflowException e) {
                lastError = e.getMessage();
                log.error("WORKFLOW.md отклонён{}: {}", Objects.nonNull(loaded) ? " (остаётся предыдущая версия)" : "",
                        e.getMessage());
            }
        } catch (IOException e) {
            lastError = "cannot read file: " + e.getMessage();
            log.error("Не удалось прочитать WORKFLOW.md: {}", e.getMessage());
        }
    }

    private WorkflowConfig defaults() {
        AppProperties.Agent agent = properties.getAgent();
        return new WorkflowConfig(agent.getDefaultId(), agent.getMaxConcurrent(), agent.getIdleTimeout(),
                agent.getTaskDir().getHookTimeout(), agent.getTaskDir().getHooks(), DEFAULT_ACTIVE_STATUSES,
                new RetryPolicy(agent.getRetry().getMaxAttempts(), agent.getRetry().getBackoff(),
                        agent.getRetry().getMaxBackoff()), agent.getTaskPrompt(), agent.getReviewPrompt(),
                agent.getReview().getMaxRounds(), null, null);
    }
}
