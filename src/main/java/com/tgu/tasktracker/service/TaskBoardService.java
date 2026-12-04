package com.tgu.tasktracker.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.TaskArtifactEntity;
import com.tgu.tasktracker.dao.model.entity.TaskCommentEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;
import com.tgu.tasktracker.dao.model.entity.WorkspaceEntity;
import com.tgu.tasktracker.dao.model.projection.TaskQuestionCount;
import com.tgu.tasktracker.dao.model.type.AgentRunKind;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.dao.model.type.TaskArtifactType;
import com.tgu.tasktracker.dao.model.type.TaskCommentAuthorType;
import com.tgu.tasktracker.dao.model.type.TaskCommentKind;
import com.tgu.tasktracker.dao.model.type.TaskIconType;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.mapper.entity.TaskEntityMapper;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;
import com.tgu.tasktracker.service.entity.AgentRunEntityService.LastRun;
import com.tgu.tasktracker.service.entity.TaskEntityService;
import com.tgu.tasktracker.service.entity.TaskArtifactEntityService;
import com.tgu.tasktracker.service.entity.TaskCommentEntityService;
import com.tgu.tasktracker.service.entity.TaskQuestionEntityService;
import com.tgu.tasktracker.service.entity.WorkspaceEntityService;
import com.tgu.tasktracker.service.workflow.RetryPolicy;
import com.tgu.tasktracker.utils.validator.ArtifactValidator;
import com.tgu.tasktracker.utils.validator.IconPayload;
import com.tgu.tasktracker.utils.validator.IconValidator;
import com.tgu.tasktracker.utils.validator.QuestionTextValidator;
import com.tgu.tasktracker.utils.validator.TaskValidator;

import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Составные операции доски: задачи, статусы, иконки и журнал вопросов-ответов.
 * Любое изменение задачи, её вопросов, ответов или иконки обновляет {@code last_modify_time} задачи.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TaskBoardService {

    /** Статусы, в которых задачу можно отдать агенту при пакетном запуске. */
    private static final Set<TaskStatus> AGENT_STATUSES = EnumSet.of(TaskStatus.BACKLOG, TaskStatus.ANALYSE,
            TaskStatus.IN_PROGRESS, TaskStatus.CHECKING);

    /** Текст комментария AI-Reviewer при успешной проверке. */
    private static final String REVIEW_OK_TEXT = "Проведена проверка агентом. Замечаний нет";

    /** Максимальная длина комментария. */
    private static final int MAX_COMMENT_LENGTH = 10_000;

    /** Период опроса БД при ожидании ответа. */
    private static final Duration ANSWER_POLL_INTERVAL = Duration.ofSeconds(2);

    private final TaskEntityService taskService;
    private final TaskQuestionEntityService questionService;
    private final TaskArtifactEntityService artifactService;
    private final TaskCommentEntityService commentService;
    private final WorkspaceEntityService workspaceService;
    private final TaskDirectoryService directoryService;
    private final AgentRunEntityService agentRunService;
    private final ArtifactValidator artifactValidator;
    private final AppProperties properties;
    private final TaskEntityMapper taskMapper;
    private final TaskValidator taskValidator;
    private final QuestionTextValidator questionTextValidator;
    private final IconValidator iconValidator;

    /**
     * Создаёт задачу в рабочей области {@code task.workspaceId}: выдаёт номер, при незаданном aiExecution берёт значение
     * области; статус по умолчанию — {@link TaskStatus#BACKLOG}, иконка — по умолчанию. {@code actor} определяет
     * признак «создана агентом».
     */
    @Transactional
    public Mono<TaskEntity> createTask(TaskEntity task, ActorType actor) {
        return Mono.deferContextual(Mono::just).flatMap(ctx -> {
            taskValidator.validate(task);
            if (Objects.isNull(task.getWorkspaceId())) {
                return Mono.<WorkspaceEntity>error(new ValidationException("Task workspace is required",
                        "Рабочая область задачи обязательна"));
            }
            return workspaceService.getById(task.getWorkspaceId());
        }).flatMap(workspace -> workspaceService.allocateNumber(workspace.getId()).map(number -> {
            task.setId(null);
            task.setStatus(Objects.isNull(task.getStatus()) ? TaskStatus.BACKLOG : task.getStatus());
            task.setAiExecution(Objects.isNull(task.getAiExecution()) ? !Boolean.FALSE.equals(workspace.getAiExecution()) : task.getAiExecution());
            task.setAiCheck(Objects.isNull(task.getAiCheck()) ? Boolean.TRUE.equals(workspace.getAiCheck()) : task.getAiCheck());
            task.setNumber(number);
            task.setWorkspaceCode(workspace.getCode());
            task.setCreatedByAgent(actor == ActorType.AGENT);
            normalizeExecution(task);
            resetIconFields(task);
            return task;
        })).flatMap(taskService::create)
                .doOnSuccess(saved -> log.info("Создана задача {} ({}-{}) со статусом {}", saved.getId(),
                        saved.getWorkspaceCode(), saved.getNumber(), saved.getStatus()))
                .doOnError(e -> log.error("Не удалось создать задачу: {}", e.getMessage()));
    }

    /**
     * Список задач со счётчиками вопросов; при непустом {@code status} — только с этим статусом.
     */
    public Flux<TaskSummary> listTasks(TaskStatus status) {
        return listTasks(status, null);
    }

    /**
     * Список задач со счётчиками вопросов; необязательные фильтры: статус и код рабочей области (неизвестный код —
     * {@link NotFoundException}).
     */
    public Flux<TaskSummary> listTasks(TaskStatus status, String workspaceCode) {
        Mono<Optional<UUID>> workspaceFilter = StringUtils.hasText(workspaceCode)
                ? workspaceService.getByCode(workspaceCode).map(workspace -> Optional.of(workspace.getId()))
                : Mono.just(Optional.<UUID>empty());
        return workspaceFilter.flatMapMany(workspaceId -> Mono.zip(
                        taskService.findAllLight(status).collectList(),
                        questionService.countByTask().collectMap(TaskQuestionCount::taskId, Function.identity()),
                        commentService.findTaskIdsWithLatestRejection().collect(Collectors.toSet()))
                .flatMapMany(tuple -> {
                    Map<UUID, TaskQuestionCount> counts = tuple.getT2();
                    Set<UUID> rejected = tuple.getT3();
                    return Flux.fromIterable(tuple.getT1().stream()
                            .filter(task -> workspaceId.isEmpty() || workspaceId.get().equals(task.getWorkspaceId()))
                            .map(task -> toSummary(task, counts.get(task.getId()), rejected.contains(task.getId())))
                            .collect(Collectors.toList()));
                }));
    }

    /**
     * Задачи, которые можно отдать агенту: с AI-исполнением, в статусах {@code BACKLOG}, {@code ANALYSE}, {@code IN_PROGRESS},
     * {@code CHECKING}; по порядку создания. При непустом коде — только из этой рабочей области (неизвестный код —
     * {@link NotFoundException}).
     */
    public Flux<TaskEntity> listAgentCandidates(String workspaceCode) {
        Mono<Optional<UUID>> workspaceFilter = StringUtils.hasText(workspaceCode)
                ? workspaceService.getByCode(workspaceCode).map(workspace -> Optional.of(workspace.getId()))
                : Mono.just(Optional.<UUID>empty());
        return workspaceFilter.flatMapMany(workspaceId -> taskService.findAllLight(null)
                .filter(task -> !Boolean.FALSE.equals(task.getAiExecution()))
                .filter(task -> AGENT_STATUSES.contains(task.getStatus()))
                .filter(task -> workspaceId.isEmpty() || workspaceId.get().equals(task.getWorkspaceId())));
    }

    /**
     * Кандидаты диспетчера (одно решение на задачу). Проверка AI-Reviewer: задача в {@code CHECKING} с AI-Review и
     * AI-исполнением, лимит кругов не исчерпан, последний запуск — исполнитель, либо задача изменена после последнего
     * запуска, либо сбой проверки с повтором (попытка + 1). Исполнитель: статус из списка активных; задача без запусков,
     * изменённая после завершения последнего запуска или возвращённая после замечаний AI-Reviewer — попытка 1; иначе —
     * повтор (попытка + 1), если последний запуск исполнителя {@code FAILED}, лимит попыток не исчерпан и пауза прошла.
     * Порядок: срок, затем время создания.
     *
     * @param statuses активные статусы из WORKFLOW.md
     * @param lastRuns последний завершённый запуск по задачам
     * @param rejectedRounds число отказов AI-Reviewer подряд по задачам (после последнего комментария человека)
     * @param maxRounds лимит кругов «исполнитель → AI-Reviewer → Analyse»
     * @param retry    политика повтора
     * @param now      текущее время
     */
    public Flux<DispatchCandidate> listDispatchCandidates(Set<TaskStatus> statuses, Map<UUID, LastRun> lastRuns,
                                                          Map<UUID, Long> rejectedRounds, int maxRounds,
                                                          RetryPolicy retry, Instant now) {
        return taskService.findAllLight(null)
                .filter(task -> !Boolean.FALSE.equals(task.getAiExecution()))
                .filter(task -> statuses.contains(task.getStatus()) || AgentLaunchService.kindFor(task) == AgentRunKind.REVIEW)
                .sort(Comparator.comparing(TaskEntity::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(TaskEntity::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder())))
                .concatMap(task -> Mono.justOrEmpty(attemptFor(task, lastRuns.get(task.getId()), rejectedRounds, maxRounds, retry, now))
                        .map(attempt -> new DispatchCandidate(task, attempt)));
    }

    private static Optional<Integer> attemptFor(TaskEntity task, LastRun last, Map<UUID, Long> rejectedRounds,
                                                int maxRounds, RetryPolicy retry, Instant now) {
        if (AgentLaunchService.kindFor(task) == AgentRunKind.REVIEW) {
            if (rejectedRounds.getOrDefault(task.getId(), 0L) >= maxRounds) {
                return Optional.empty();
            }
            if (Objects.isNull(last) || last.kind() == AgentRunKind.WORK || changedSince(task, last.finishedAt())) {
                return Optional.of(1);
            }
            return retryAttempt(last, AgentRunKind.REVIEW, retry, now);
        }
        if (Objects.isNull(last) || changedSince(task, last.finishedAt())
                || (last.kind() == AgentRunKind.REVIEW && last.status() == AgentRunStatus.SUCCESS)) {
            return Optional.of(1);
        }
        return retryAttempt(last, AgentRunKind.WORK, retry, now);
    }

    /** Повтор сбойного запуска указанного типа: лимит попыток не исчерпан и пауза после сбоя прошла. */
    private static Optional<Integer> retryAttempt(LastRun last, AgentRunKind kind, RetryPolicy retry, Instant now) {
        boolean retryDue = last.kind() == kind && last.status() == AgentRunStatus.FAILED
                && last.attempt() < retry.maxAttempts()
                && !last.finishedAt().plus(retry.delayAfter(last.attempt())).isAfter(now);
        return retryDue ? Optional.of(last.attempt() + 1) : Optional.empty();
    }

    private static boolean changedSince(TaskEntity task, Instant finishedAt) {
        return Objects.nonNull(task.getLastModifyTime()) && task.getLastModifyTime().isAfter(finishedAt);
    }

    /**
     * Идентификатор задачи по UUID или ключу {@code TEAM-1}.
     */
    public Mono<UUID> resolveTaskId(String idOrKey) {
        return taskService.resolveId(idOrKey);
    }

    /**
     * Создаёт задачу в рабочей области по её коду (регистр не важен); неизвестный код — {@link NotFoundException}.
     */
    @Transactional
    public Mono<TaskEntity> createTaskInWorkspace(String workspaceCode, TaskEntity task, ActorType actor) {
        return workspaceService.getByCode(workspaceCode).flatMap(workspace -> {
            task.setWorkspaceId(workspace.getId());
            return createTask(task, actor);
        });
    }

    /**
     * Агент меняет исполнение только у задач, которые создал сам; у остальных — {@link ImpossibleOperationException}.
     */
    @Transactional
    public Mono<TaskEntity> changeAiExecutionByAgent(UUID taskId, boolean aiExecution) {
        return taskService.getById(taskId).flatMap(task -> {
            if (!Boolean.TRUE.equals(task.getCreatedByAgent())) {
                return Mono.<TaskEntity>error(new ImpossibleOperationException(
                        "Agents may change ai_execution only on tasks they created: " + taskId,
                        "Агент может менять исполнение только у созданных им задач"));
            }
            task.setAiExecution(aiExecution);
            normalizeExecution(task);
            return taskService.update(task);
        }).doOnSuccess(saved -> log.info("Агент изменил исполнение задачи {}: aiExecution {}", taskId, aiExecution))
                .doOnError(e -> log.error("Агент не смог изменить исполнение задачи {}: {}", taskId, e.getMessage()));
    }

    /**
     * Изменение задачи агентом (MCP {@code update_task}). Без {@code aiExecution} задачу с ручным исполнением менять нельзя; с {@code aiExecution}
     * сначала меняется исполнение (только у созданных агентом задач), затем — переданные поля, если метка снята.
     */
    @Transactional
    public Mono<TaskEntity> updateTaskByAgent(UUID taskId, String title, String description, Instant dueDate, Boolean aiExecution) {
        Mono<TaskEntity> patch = Mono.defer(() -> getTaskForExecutor(taskId)
                .then(Mono.defer(() -> patchTask(taskId, title, description, dueDate))));
        if (Objects.isNull(aiExecution)) {
            return patch;
        }
        boolean hasFields = Objects.nonNull(title) || Objects.nonNull(description) || Objects.nonNull(dueDate);
        Mono<TaskEntity> changed = changeAiExecutionByAgent(taskId, aiExecution);
        return hasFields ? changed.then(patch) : changed;
    }

    /**
     * Задача с журналом вопросов.
     */
    public Mono<TaskDetails> getTask(UUID taskId) {
        return Mono.zip(taskService.getLightById(taskId), questionService.findByTaskId(taskId).collectList(),
                        artifactService.findLightByTaskId(taskId).collectList(),
                        commentService.findByTaskId(taskId).collectList())
                .map(tuple -> new TaskDetails(tuple.getT1(), tuple.getT2(), tuple.getT3(), tuple.getT4()));
    }

    /**
     * Комментарии задачи от старых к новым.
     */
    public Flux<TaskCommentEntity> listComments(UUID taskId) {
        return taskService.getLightById(taskId).thenMany(commentService.findByTaskId(taskId));
    }

    /**
     * Добавляет комментарий человека; текст не пустой, корректно закодирован и не длиннее {@value #MAX_COMMENT_LENGTH} символов.
     */
    @Transactional
    public Mono<TaskCommentEntity> addComment(UUID taskId, String text) {
        return Mono.defer(() -> {
            questionTextValidator.validate(text);
            if (text.length() > MAX_COMMENT_LENGTH) {
                return Mono.<TaskCommentEntity>error(new ValidationException("Comment is too long: " + text.length(),
                        "Комментарий длиннее " + MAX_COMMENT_LENGTH + " символов"));
            }
            return taskService.getLightById(taskId).then(commentService.create(TaskCommentEntity.builder()
                    .taskId(taskId)
                    .authorType(TaskCommentAuthorType.HUMAN)
                    .kind(TaskCommentKind.COMMENT)
                    .text(text.trim())
                    .build()));
        }).flatMap(saved -> taskService.touch(taskId).thenReturn(saved))
                .doOnSuccess(saved -> log.info("К задаче {} добавлен комментарий {}", taskId, saved.getId()))
                .doOnError(e -> log.error("Не удалось добавить комментарий к задаче {}: {}", taskId, e.getMessage()));
    }

    /**
     * Удаляет обычный комментарий; вердикт AI-Reviewer удалить нельзя.
     */
    @Transactional
    public Mono<Void> deleteComment(UUID taskId, UUID commentId) {
        return taskService.getLightById(taskId)
                .then(commentService.getByIdAndTaskId(commentId, taskId))
                .flatMap(comment -> comment.getKind() != TaskCommentKind.COMMENT
                        ? Mono.<Void>error(new ImpossibleOperationException(
                        "Review verdict cannot be deleted: " + commentId, "Вердикт AI-Reviewer удалить нельзя"))
                        : commentService.deleteByIdAndTaskId(commentId, taskId).then(taskService.touch(taskId)))
                .doOnSuccess(v -> log.info("Удалён комментарий {} задачи {}", commentId, taskId))
                .doOnError(e -> log.error("Не удалось удалить комментарий {} задачи {}: {}", commentId, taskId,
                        e.getMessage()));
    }

    /**
     * Редактирование всех полей задачи (кроме иконки); статус меняется, только если он задан.
     */
    @Transactional
    public Mono<TaskEntity> updateTask(UUID taskId, TaskEntity source) {
        return taskService.getById(taskId).flatMap(target -> {
            taskMapper.patchEntityFromEntity(source, target);
            if (Objects.nonNull(source.getAgentModel()) && source.getAgentModel().isBlank()) {
                target.setAgentModel(null);
            }
            normalizeExecution(target);
            taskValidator.validate(target);
            return taskService.update(target);
        }).doOnSuccess(saved -> log.info("Обновлена задача {}", taskId))
                .doOnError(e -> log.error("Не удалось обновить задачу {}: {}", taskId, e.getMessage()));
    }

    /**
     * У задач с ручным исполнением агента нет: при создании или переводе на ручное исполнение выбор агента и его модели сбрасывается.
     */
    private void normalizeExecution(TaskEntity task) {
        if (Boolean.FALSE.equals(task.getAiExecution())) {
            task.setAgent(null);
            task.setAgentModel(null);
            task.setAiCheck(false);
        }
    }

    /**
     * Частичное обновление: меняются только непустые параметры.
     */
    @Transactional
    public Mono<TaskEntity> patchTask(UUID taskId, String title, String description, Instant dueDate) {
        return taskService.getById(taskId).flatMap(target -> {
            if (Objects.nonNull(title)) {
                target.setTitle(title);
            }
            if (Objects.nonNull(description)) {
                target.setDescription(description);
            }
            if (Objects.nonNull(dueDate)) {
                target.setDueDate(dueDate);
            }
            taskValidator.validate(target);
            return taskService.update(target);
        }).doOnSuccess(saved -> log.info("Частично обновлена задача {}", taskId))
                .doOnError(e -> log.error("Не удалось обновить задачу {}: {}", taskId, e.getMessage()));
    }

    /**
     * Смена статуса на любой (порядок этапов не ограничен). Перевести задачу в {@link TaskStatus#DONE}
     * может только человек (агенту максимум доступен {@link TaskStatus#CHECKING}); у задачи с AI-Review — только
     * AI-Reviewer при успешной проверке (каталог после него очищается по завершении запуска проверки,
     * см. {@link #cleanupIfDone}).
     */
    @Transactional
    public Mono<TaskEntity> changeStatus(UUID taskId, TaskStatus status, ActorType actor) {
        if (Objects.isNull(status)) {
            return Mono.error(new ValidationException("Task status is required", "Статус задачи обязателен"));
        }
        return taskService.getById(taskId).flatMap(task -> {
            if (status == TaskStatus.DONE) {
                ImpossibleOperationException denied = doneDenied(task, actor);
                if (Objects.nonNull(denied)) {
                    return Mono.<TaskEntity>error(denied);
                }
            }
            task.setStatus(status);
            return taskService.update(task);
        }).flatMap(saved -> status == TaskStatus.DONE && actor != ActorType.REVIEWER
                        ? removeDirectoryIfIdle(saved).thenReturn(saved)
                        : Mono.just(saved))
                .doOnSuccess(saved -> log.info("Задача {} переведена в статус {}", taskId, status))
                .doOnError(e -> log.error("Не удалось сменить статус задачи {}: {}", taskId, e.getMessage()));
    }

    /**
     * Завершает проверку (AI-Reviewer): в одной транзакции пишет комментарий и меняет статус. Замечаний нет —
     * комментарий {@code REVIEW_OK} и {@code DONE}; есть замечания ({@code comment} обязателен) — комментарий
     * {@code REVIEW_REJECTED} и {@code ANALYSE}. Принимается только при активном запуске проверки и статусе
     * {@code CHECKING}.
     */
    @Transactional
    public Mono<TaskEntity> submitReview(UUID taskId, boolean approved, String comment) {
        return agentRunService.findActiveReview(taskId)
                .switchIfEmpty(Mono.error(new ImpossibleOperationException("No active review run for task " + taskId,
                        "Проверку может завершить только запущенный AI-Reviewer")))
                .flatMap(run -> taskService.getById(taskId).flatMap(task -> {
                    if (task.getStatus() != TaskStatus.CHECKING) {
                        return Mono.<TaskEntity>error(new ImpossibleOperationException(
                                "Task is not in CHECKING: " + taskId, "Задача не в статусе Checking"));
                    }
                    String remarks = StringUtils.hasText(comment) ? comment.trim() : null;
                    if (!approved && Objects.isNull(remarks)) {
                        return Mono.<TaskEntity>error(new ValidationException(
                                "Remarks are required when review is rejected", "Укажите замечания"));
                    }
                    if (Objects.nonNull(remarks)) {
                        questionTextValidator.validate(remarks);
                    }
                    String text = !approved ? remarks
                            : Objects.isNull(remarks) ? REVIEW_OK_TEXT : REVIEW_OK_TEXT + "\n" + remarks;
                    return commentService.create(TaskCommentEntity.builder()
                                    .taskId(taskId)
                                    .authorType(TaskCommentAuthorType.AI_REVIEWER)
                                    .kind(approved ? TaskCommentKind.REVIEW_OK : TaskCommentKind.REVIEW_REJECTED)
                                    .text(text)
                                    .build())
                            .then(changeStatus(taskId, approved ? TaskStatus.DONE : TaskStatus.ANALYSE, ActorType.REVIEWER))
                            .flatMap(saved -> agentRunService.setReviewApproved(run.getId(), approved).thenReturn(saved));
                }))
                .doOnSuccess(saved -> log.info("Проверка задачи {} завершена: замечаний нет = {}, статус {}", taskId,
                        approved, saved.getStatus()))
                .doOnError(e -> log.error("Не удалось завершить проверку задачи {}: {}", taskId, e.getMessage()));
    }

    /**
     * Удаляет каталог задачи после завершения запуска проверки, если задача закрыта ({@code DONE}).
     */
    public Mono<Void> cleanupIfDone(UUID taskId) {
        return taskService.getLightById(taskId)
                .filter(task -> task.getStatus() == TaskStatus.DONE)
                .flatMap(this::removeDirectoryIfIdle);
    }

    /**
     * Запрет перевода в {@code DONE}: у задачи с AI-Review — всем, кроме AI-Reviewer; у остальных — всем, кроме человека.
     */
    private static ImpossibleOperationException doneDenied(TaskEntity task, ActorType actor) {
        if (Boolean.TRUE.equals(task.getAiCheck())) {
            return actor == ActorType.REVIEWER ? null : new ImpossibleOperationException(
                    "Task has AI-Review enabled: only AI-Reviewer may move it to DONE: " + task.getId(),
                    "У задачи включён AI-Review: в Done её переводит только AI-Reviewer. "
                            + "Чтобы закрыть вручную, снимите галочку AI-Review");
        }
        return actor == ActorType.HUMAN ? null : new ImpossibleOperationException(
                "Agents must not move a task to DONE: " + task.getId(), "Перевести задачу в Done может только человек");
    }

    private Mono<Boolean> hasActiveRun(UUID taskId) {
        return agentRunService.search(taskId, null, true).hasElements();
    }

    /**
     * Удаляет каталог задачи, если у неё нет активного запуска агента; сбой очистки логируется и не прерывает операцию.
     */
    private Mono<Void> removeDirectoryIfIdle(TaskEntity task) {
        return hasActiveRun(task.getId()).flatMap(active -> {
            if (active) {
                log.warn("У задачи {} есть активный запуск агента: каталог не удаляется", task.getId());
                return Mono.<Void>empty();
            }
            return removeDirectory(task);
        }).onErrorResume(e -> {
            log.warn("Не удалось проверить запуски задачи {} перед очисткой каталога: {}", task.getId(), e.getMessage());
            return Mono.empty();
        });
    }

    private Mono<Void> removeDirectory(TaskEntity task) {
        return directoryService.remove(task).onErrorResume(e -> {
            log.warn("Не удалось удалить каталог задачи {}: {}", task.getId(), e.getMessage());
            return Mono.empty();
        });
    }

    /**
     * Удаляет задачу вместе с вопросами (каскад в БД).
     */
    @Transactional
    public Mono<Void> deleteTask(UUID taskId) {
        return taskService.getLightById(taskId)
                .flatMap(task -> hasActiveRun(taskId).flatMap(active -> taskService.deleteById(taskId)
                        .then(active ? Mono.<Void>empty() : removeDirectory(task))))
                .doOnSuccess(v -> log.info("Удалена задача {}", taskId))
                .doOnError(e -> log.error("Не удалось удалить задачу {}: {}", taskId, e.getMessage()));
    }

    /**
     * Устанавливает эмодзи в качестве иконки.
     */
    @Transactional
    public Mono<TaskEntity> setEmojiIcon(UUID taskId, String emoji) {
        return Mono.defer(() -> {
            iconValidator.validateEmoji(emoji);
            return taskService.getById(taskId).flatMap(task -> {
                resetIconFields(task);
                task.setIconType(TaskIconType.EMOJI);
                task.setIconEmoji(emoji);
                return taskService.update(task);
            });
        }).doOnSuccess(saved -> log.info("Задаче {} установлена эмодзи-иконка", taskId))
                .doOnError(e -> log.error("Не удалось установить иконку задачи {}: {}", taskId, e.getMessage()));
    }

    /**
     * Устанавливает загруженную картинку в качестве иконки.
     */
    @Transactional
    public Mono<TaskEntity> setImageIcon(UUID taskId, String contentType, byte[] data) {
        return Mono.defer(() -> {
            iconValidator.validate(new IconPayload(contentType, data));
            return taskService.getById(taskId).flatMap(task -> {
                resetIconFields(task);
                task.setIconType(TaskIconType.IMAGE);
                task.setIconContentType(contentType.toLowerCase(Locale.ROOT));
                task.setIconData(data);
                return taskService.update(task);
            });
        }).doOnSuccess(saved -> log.info("Задаче {} установлена иконка-картинка, байт: {}", taskId, data.length))
                .doOnError(e -> log.error("Не удалось установить иконку задачи {}: {}", taskId, e.getMessage()));
    }

    /**
     * Сбрасывает иконку к значению по умолчанию.
     */
    @Transactional
    public Mono<TaskEntity> resetIcon(UUID taskId) {
        return taskService.getById(taskId).flatMap(task -> {
            resetIconFields(task);
            return taskService.update(task);
        }).doOnSuccess(saved -> log.info("Иконка задачи {} сброшена", taskId))
                .doOnError(e -> log.error("Не удалось сбросить иконку задачи {}: {}", taskId, e.getMessage()));
    }

    /**
     * Задача с данными иконки.
     */
    public Mono<TaskEntity> getIcon(UUID taskId) {
        return taskService.getById(taskId);
    }

    /**
     * Добавляет вопрос агента к задаче и сразу переводит задачу в {@link TaskStatus#REVISION}.
     */
    @Transactional
    public Mono<TaskQuestionEntity> addQuestion(UUID taskId, TaskQuestionEntity question) {
        return Mono.defer(() -> {
            questionTextValidator.validate(question.getText());
            return taskService.getById(taskId).flatMap(task -> {
                task.setStatus(TaskStatus.REVISION);
                return taskService.update(task);
            }).flatMap(task -> {
                question.setId(null);
                question.setTaskId(taskId);
                question.setAnswer(null);
                question.setAnswerTime(null);
                return questionService.create(question);
            });
        }).doOnSuccess(saved -> log.info("К задаче {} добавлен вопрос {}, задача переведена в REVISION", taskId,
                saved.getId()))
                .doOnError(e -> log.error("Не удалось добавить вопрос к задаче {}: {}", taskId, e.getMessage()));
    }

    /**
     * Удаляет вопрос вместе с ответом.
     */
    @Transactional
    public Mono<Void> deleteQuestion(UUID taskId, UUID questionId) {
        return taskService.getLightById(taskId)
                .then(questionService.deleteByIdAndTaskId(questionId, taskId))
                .then(taskService.touch(taskId))
                .doOnSuccess(v -> log.info("Удалён вопрос {} задачи {}", questionId, taskId))
                .doOnError(e -> log.error("Не удалось удалить вопрос {} задачи {}: {}", questionId, taskId,
                        e.getMessage()));
    }

    /**
     * Оставляет или изменяет ответ на вопрос.
     */
    @Transactional
    public Mono<TaskQuestionEntity> setAnswer(UUID taskId, UUID questionId, String answer) {
        return Mono.defer(() -> {
            questionTextValidator.validate(answer);
            return taskService.getLightById(taskId)
                    .then(questionService.getByIdAndTaskId(questionId, taskId))
                    .flatMap(question -> {
                        question.setAnswer(answer);
                        question.setAnswerTime(Instant.now());
                        return questionService.update(question);
                    })
                    .flatMap(saved -> taskService.touch(taskId).thenReturn(saved));
        }).doOnSuccess(saved -> log.info("Записан ответ на вопрос {} задачи {}", questionId, taskId))
                .doOnError(e -> log.error("Не удалось записать ответ на вопрос {} задачи {}: {}", questionId, taskId,
                        e.getMessage()));
    }

    /**
     * Удаляет ответ; вопрос остаётся.
     */
    @Transactional
    public Mono<TaskQuestionEntity> deleteAnswer(UUID taskId, UUID questionId) {
        return taskService.getLightById(taskId)
                .then(questionService.getByIdAndTaskId(questionId, taskId))
                .flatMap(question -> {
                    question.setAnswer(null);
                    question.setAnswerTime(null);
                    return questionService.update(question);
                })
                .flatMap(saved -> taskService.touch(taskId).thenReturn(saved))
                .doOnSuccess(saved -> log.info("Удалён ответ на вопрос {} задачи {}", questionId, taskId))
                .doOnError(e -> log.error("Не удалось удалить ответ на вопрос {} задачи {}: {}", questionId, taskId,
                        e.getMessage()));
    }

    /**
     * Записывает решение задачи (Markdown); пустое значение очищает решение.
     */
    @Transactional
    public Mono<TaskEntity> setSolution(UUID taskId, String solution) {
        return taskService.getById(taskId).flatMap(task -> {
            task.setSolution(Objects.isNull(solution) ? "" : solution);
            taskValidator.validate(task);
            return taskService.update(task);
        }).doOnSuccess(saved -> log.info("Записано решение задачи {}", taskId))
                .doOnError(e -> log.error("Не удалось записать решение задачи {}: {}", taskId, e.getMessage()));
    }

    /**
     * Прикладывает файл к задаче.
     */
    @Transactional
    public Mono<TaskArtifactEntity> addFileArtifact(UUID taskId, String fileName, String contentType, byte[] data) {
        return Mono.defer(() -> {
            String name = cleanFileName(fileName);
            artifactValidator.validateFile(name, data);
            return checkArtifactLimit(taskId).then(Mono.defer(() -> artifactService.create(TaskArtifactEntity.builder()
                    .taskId(taskId)
                    .type(TaskArtifactType.FILE)
                    .name(name)
                    .contentType(safeContentType(contentType))
                    .size((long) data.length)
                    .data(data)
                    .build())));
        }).flatMap(saved -> taskService.touch(taskId).thenReturn(saved))
                .doOnSuccess(saved -> log.info("К задаче {} приложен файл {}", taskId, saved.getName()))
                .doOnError(e -> log.error("Не удалось приложить файл к задаче {}: {}", taskId, e.getMessage()));
    }

    /**
     * Прикладывает ссылку на web-ресурс к задаче.
     */
    @Transactional
    public Mono<TaskArtifactEntity> addLinkArtifact(UUID taskId, String url, String name) {
        return Mono.defer(() -> {
            artifactValidator.validateLink(url, name);
            String trimmed = url.trim();
            return checkArtifactLimit(taskId).then(Mono.defer(() -> artifactService.create(TaskArtifactEntity.builder()
                    .taskId(taskId)
                    .type(TaskArtifactType.LINK)
                    .name(StringUtils.hasText(name) ? name.trim() : trimmed)
                    .url(trimmed)
                    .build())));
        }).flatMap(saved -> taskService.touch(taskId).thenReturn(saved))
                .doOnSuccess(saved -> log.info("К задаче {} добавлена ссылка {}", taskId, saved.getUrl()))
                .doOnError(e -> log.error("Не удалось добавить ссылку к задаче {}: {}", taskId, e.getMessage()));
    }

    /**
     * Удаляет артефакт задачи.
     */
    @Transactional
    public Mono<Void> deleteArtifact(UUID taskId, UUID artifactId) {
        return taskService.getLightById(taskId)
                .then(artifactService.deleteByIdAndTaskId(artifactId, taskId))
                .then(taskService.touch(taskId))
                .doOnSuccess(v -> log.info("Удалён артефакт {} задачи {}", artifactId, taskId))
                .doOnError(e -> log.error("Не удалось удалить артефакт {} задачи {}: {}", artifactId, taskId,
                        e.getMessage()));
    }

    /**
     * Файл-артефакт для скачивания; ссылки скачать нельзя.
     */
    public Mono<TaskArtifactEntity> getFileArtifact(UUID taskId, UUID artifactId) {
        return artifactService.getByIdAndTaskId(artifactId, taskId)
                .filter(artifact -> artifact.getType() == TaskArtifactType.FILE)
                .switchIfEmpty(Mono.error(new ValidationException("Artifact is not a file: " + artifactId,
                        "Вложение не является файлом")));
    }

    /**
     * Файл-артефакт для просмотра в браузере; типы, которые нельзя открыть без скачивания, отклоняются.
     */
    public Mono<TaskArtifactEntity> getViewableArtifact(UUID taskId, UUID artifactId) {
        return getFileArtifact(taskId, artifactId).flatMap(artifact -> Objects.isNull(
                ArtifactValidator.viewContentType(artifact.getName()))
                ? Mono.<TaskArtifactEntity>error(new ValidationException("Artifact is not viewable: " + artifactId,
                "Этот тип файла нельзя открыть для просмотра, скачайте его"))
                : Mono.just(artifact));
    }

    /**
     * Задача для работы агента: если у задачи ручное исполнение, агентам её брать в работу запрещено.
     */
    public Mono<TaskEntity> getTaskForAgent(UUID taskId) {
        return taskService.getLightById(taskId).flatMap(task -> Boolean.FALSE.equals(task.getAiExecution())
                ? Mono.<TaskEntity>error(new ImpossibleOperationException("Task " + taskId + " has manual execution: "
                + "agents must not work on it", "У задачи ручное исполнение: агентам запрещено брать её в работу"))
                : Mono.just(task));
    }

    /**
     * Задача для записи исполнителем (изменение полей, решение, вложения): как {@link #getTaskForAgent}, но во время
     * проверки AI-Reviewer запись запрещена.
     */
    public Mono<TaskEntity> getTaskForExecutor(UUID taskId) {
        return getTaskForAgent(taskId).flatMap(task -> agentRunService.findActiveReview(taskId).hasElement()
                .flatMap(reviewing -> reviewing
                        ? Mono.<TaskEntity>error(new ImpossibleOperationException(
                        "AI-Reviewer must not change the task: " + taskId,
                        "AI-Reviewer не может изменять задачу, решение и вложения"))
                        : Mono.just(task)));
    }

    /**
     * Ждёт ответ на вопрос не дольше {@code timeout}; если ответа нет — пустой результат.
     * Ответ можно оставить в интерфейсе или записать агентом из консоли.
     */
    public Mono<TaskQuestionEntity> awaitAnswer(UUID taskId, UUID questionId, Duration timeout) {
        long polls = Math.max(1, timeout.toMillis() / ANSWER_POLL_INTERVAL.toMillis());
        return taskService.getLightById(taskId)
                .thenMany(Flux.interval(Duration.ZERO, ANSWER_POLL_INTERVAL).take(polls)
                        .concatMap(tick -> questionService.getByIdAndTaskId(questionId, taskId)))
                .filter(question -> Objects.nonNull(question.getAnswer()))
                .next();
    }

    /**
     * Вопросы задачи без ответа.
     */
    public Flux<TaskQuestionEntity> getUnansweredQuestions(UUID taskId) {
        return taskService.getLightById(taskId).thenMany(questionService.findUnansweredByTaskId(taskId));
    }

    private Mono<Void> checkArtifactLimit(UUID taskId) {
        return taskService.getLightById(taskId)
                .then(artifactService.findLightByTaskId(taskId).count())
                .flatMap(count -> count >= properties.getArtifact().getMaxPerTask()
                        ? Mono.<Void>error(new ValidationException("Too many artifacts: " + count,
                        "Достигнут предел вложений у задачи"))
                        : Mono.<Void>empty());
    }

    private String cleanFileName(String fileName) {
        if (!StringUtils.hasText(fileName)) {
            return fileName;
        }
        String normalized = fileName.replace('\\', '/');
        return normalized.substring(normalized.lastIndexOf('/') + 1).trim();
    }

    private String safeContentType(String contentType) {
        try {
            MediaType type = StringUtils.hasText(contentType) ? MediaType.parseMediaType(contentType) : null;
            return type == null || type.isWildcardType() || type.isWildcardSubtype()
                    ? MediaType.APPLICATION_OCTET_STREAM_VALUE : type.getType() + "/" + type.getSubtype();
        } catch (InvalidMediaTypeException e) {
            return MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }
    }

    private TaskSummary toSummary(TaskEntity task, TaskQuestionCount count, boolean reviewRejected) {
        return Objects.isNull(count)
                ? new TaskSummary(task, 0, 0, reviewRejected)
                : new TaskSummary(task, count.total(), count.unanswered(), reviewRejected);
    }

    private void resetIconFields(TaskEntity task) {
        task.setIconType(TaskIconType.DEFAULT);
        task.setIconEmoji(null);
        task.setIconContentType(null);
        task.setIconData(null);
    }
}
