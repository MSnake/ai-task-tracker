package com.tgu.tasktracker.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;
import com.tgu.tasktracker.dao.model.projection.TaskQuestionCount;
import com.tgu.tasktracker.dao.model.type.TaskIconType;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.mapper.entity.TaskEntityMapper;
import com.tgu.tasktracker.service.entity.TaskEntityService;
import com.tgu.tasktracker.service.entity.TaskQuestionEntityService;
import com.tgu.tasktracker.utils.validator.IconPayload;
import com.tgu.tasktracker.utils.validator.IconValidator;
import com.tgu.tasktracker.utils.validator.QuestionTextValidator;
import com.tgu.tasktracker.utils.validator.TaskValidator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    /** Период опроса БД при ожидании ответа. */
    private static final Duration ANSWER_POLL_INTERVAL = Duration.ofSeconds(2);

    private final TaskEntityService taskService;
    private final TaskQuestionEntityService questionService;
    private final TaskEntityMapper taskMapper;
    private final TaskValidator taskValidator;
    private final QuestionTextValidator questionTextValidator;
    private final IconValidator iconValidator;

    /**
     * Создаёт задачу; статус по умолчанию — {@link TaskStatus#BACKLOG}, иконка — по умолчанию.
     */
    @Transactional
    public Mono<TaskEntity> createTask(TaskEntity task) {
        return Mono.deferContextual(Mono::just).flatMap(ctx -> {
            taskValidator.validate(task);
            task.setId(null);
            task.setStatus(Objects.isNull(task.getStatus()) ? TaskStatus.BACKLOG : task.getStatus());
            task.setManual(Boolean.TRUE.equals(task.getManual()));
            resetIconFields(task);
            return taskService.create(task);
        }).doOnSuccess(saved -> log.info("Создана задача {} со статусом {}", saved.getId(), saved.getStatus()))
                .doOnError(e -> log.error("Не удалось создать задачу: {}", e.getMessage()));
    }

    /**
     * Список задач со счётчиками вопросов; при непустом {@code status} — только с этим статусом.
     */
    public Flux<TaskSummary> listTasks(TaskStatus status) {
        return Mono.zip(
                        taskService.findAllLight(status).collectList(),
                        questionService.countByTask().collectMap(TaskQuestionCount::taskId, Function.identity()))
                .flatMapMany(tuple -> {
                    Map<UUID, TaskQuestionCount> counts = tuple.getT2();
                    return Flux.fromIterable(tuple.getT1().stream()
                            .map(task -> toSummary(task, counts.get(task.getId())))
                            .collect(Collectors.toList()));
                });
    }

    /**
     * Задача с журналом вопросов.
     */
    public Mono<TaskDetails> getTask(UUID taskId) {
        return Mono.zip(taskService.getLightById(taskId), questionService.findByTaskId(taskId).collectList())
                .map(tuple -> new TaskDetails(tuple.getT1(), tuple.getT2()));
    }

    /**
     * Редактирование всех полей задачи (кроме иконки); статус меняется, только если он задан.
     */
    @Transactional
    public Mono<TaskEntity> updateTask(UUID taskId, TaskEntity source) {
        return taskService.getById(taskId).flatMap(target -> {
            taskMapper.patchEntityFromEntity(source, target);
            taskValidator.validate(target);
            return taskService.update(target);
        }).doOnSuccess(saved -> log.info("Обновлена задача {}", taskId))
                .doOnError(e -> log.error("Не удалось обновить задачу {}: {}", taskId, e.getMessage()));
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
     * Смена статуса на любой (порядок этапов не ограничен).
     */
    @Transactional
    public Mono<TaskEntity> changeStatus(UUID taskId, TaskStatus status) {
        if (Objects.isNull(status)) {
            return Mono.error(new ValidationException("Task status is required", "Статус задачи обязателен"));
        }
        return taskService.getById(taskId).flatMap(task -> {
            task.setStatus(status);
            return taskService.update(task);
        }).doOnSuccess(saved -> log.info("Задача {} переведена в статус {}", taskId, status))
                .doOnError(e -> log.error("Не удалось сменить статус задачи {}: {}", taskId, e.getMessage()));
    }

    /**
     * Удаляет задачу вместе с вопросами (каскад в БД).
     */
    @Transactional
    public Mono<Void> deleteTask(UUID taskId) {
        return taskService.getLightById(taskId)
                .flatMap(task -> taskService.deleteById(taskId))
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
     * Задача для работы агента: если задача помечена Manual, агентам её брать в работу запрещено.
     */
    public Mono<TaskEntity> getTaskForAgent(UUID taskId) {
        return taskService.getLightById(taskId).flatMap(task -> Boolean.TRUE.equals(task.getManual())
                ? Mono.<TaskEntity>error(new ImpossibleOperationException("Task " + taskId + " is marked Manual: "
                + "agents must not work on it", "Задача помечена как Manual: агентам запрещено брать её в работу"))
                : Mono.just(task));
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

    private TaskSummary toSummary(TaskEntity task, TaskQuestionCount count) {
        return Objects.isNull(count)
                ? new TaskSummary(task, 0, 0)
                : new TaskSummary(task, count.total(), count.unanswered());
    }

    private void resetIconFields(TaskEntity task) {
        task.setIconType(TaskIconType.DEFAULT);
        task.setIconEmoji(null);
        task.setIconContentType(null);
        task.setIconData(null);
    }
}
