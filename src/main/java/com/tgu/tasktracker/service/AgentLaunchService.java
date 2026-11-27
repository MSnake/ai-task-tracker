package com.tgu.tasktracker.service;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;
import com.tgu.tasktracker.utils.TaskKeyUtils;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Запуск ИИ-агентов для работы над задачами. Команда берётся только из конфигурации {@code app.agent.profiles},
 * в неё подставляется задание; пользовательский ввод в команду не попадает (только UUID задачи).
 * Каждый запуск фиксируется в {@code agent_run}, процесс хранится в {@link AgentProcessRegistry}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentLaunchService {

    private static final DateTimeFormatter LOG_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
            .withZone(ZoneOffset.UTC);
    private static final String PROMPT_PLACEHOLDER = "{prompt}";
    private static final String TASK_PLACEHOLDER = "{taskId}";
    private static final String MODEL_PLACEHOLDER = "{model}";
    private static final String KEY_PLACEHOLDER = "{taskKey}";
    private static final String GUIDE_PLACEHOLDER = "{guidePath}";

    /** Сколько агентов стартует одновременно при пакетном запуске (хуки создания каталога могут быть долгими). */
    private static final int BATCH_PARALLELISM = 4;

    private final AppProperties properties;
    private final TaskBoardService boardService;
    private final AgentProcessStarter processStarter;
    private final AgentRunEntityService runService;
    private final AgentProcessRegistry registry;
    private final TaskDirectoryService directoryService;

    /**
     * Запускает агента для одной задачи в каталоге задачи; задача с меткой Manual отклоняется.
     */
    public Mono<AgentRunEntity> runForTask(UUID taskId) {
        return boardService.getTaskForAgent(taskId).flatMap(this::launchForTask);
    }

    /**
     * Результат пакетного запуска: запущенные агенты, число подходящих задач, сбои и задачи, не запущенные из-за лимита.
     */
    public record BatchRunResult(List<AgentRunEntity> runs, int eligible, int failed, int skippedByLimit) {
    }

    /**
     * Пакетный запуск: по агенту на каждую подходящую задачу рабочей области (при пустом коде — всех областей), каждый
     * в каталоге своей задачи. Подходящая задача: не Manual, статус BACKLOG/ANALYSE/IN_PROGRESS/CHECKING, нет активного
     * запуска. Число одновременно активных запусков ограничено {@code app.agent.max-concurrent}; сбой одной задачи не
     * прерывает остальные.
     */
    public Mono<BatchRunResult> runBatch(String workspaceCode) {
        return Mono.deferContextual(Mono::just).flatMap(ctx -> {
            ensureEnabled();
            return Mono.zip(boardService.listAgentCandidates(workspaceCode).collectList(),
                    runService.findActive().collectList());
        }).flatMap(tuple -> {
            List<AgentRunEntity> active = tuple.getT2();
            Set<UUID> busy = active.stream().map(AgentRunEntity::getTaskId).filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            List<TaskEntity> eligible = tuple.getT1().stream().filter(task -> !busy.contains(task.getId())).toList();
            int free = Math.max(0, properties.getAgent().getMaxConcurrent() - active.size());
            List<TaskEntity> toStart = eligible.subList(0, Math.min(free, eligible.size()));
            int skipped = eligible.size() - toStart.size();
            return Flux.fromIterable(toStart)
                    .flatMapSequential(task -> boardService.getTaskForAgent(task.getId()).flatMap(this::launchForTask)
                            .map(Optional::of)
                            .onErrorResume(e -> {
                                log.warn("Пакетный запуск: не удалось запустить агента для задачи {}: {}", task.getId(),
                                        e.getMessage());
                                return Mono.just(Optional.<AgentRunEntity>empty());
                            }), BATCH_PARALLELISM)
                    .collectList()
                    .map(results -> new BatchRunResult(
                            results.stream().flatMap(Optional::stream).toList(), eligible.size(),
                            (int) results.stream().filter(Optional::isEmpty).count(), skipped));
        }).doOnSuccess(result -> log.info("Пакетный запуск (область {}): подходящих {}, запущено {}, сбоев {}, по лимиту пропущено {}",
                workspaceCode, result.eligible(), result.runs().size(), result.failed(), result.skippedByLimit()));
    }

    /**
     * Агенты из конфигурации, которые установлены локально (в порядке конфигурации).
     */
    public Mono<List<AppProperties.Profile>> listAvailable() {
        return Mono.fromCallable(this::availableProfiles).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * Идентификатор агента по умолчанию среди доступных: настроенный, иначе первый доступный; пусто, если агентов нет.
     */
    public Mono<String> defaultAgentId() {
        return listAvailable().flatMap(available -> available.isEmpty()
                ? Mono.<String>empty() : Mono.just(pickDefault(available).getId()));
    }

    /**
     * Запуск для задачи: сначала регистрируется запуск (занимает частичный индекс активного запуска задачи), затем
     * готовится каталог (хуки), затем стартует процесс. Сбой подготовки переводит запуск в {@code FAILED}.
     */
    private Mono<AgentRunEntity> launchForTask(TaskEntity task) {
        String prompt = properties.getAgent().getTaskPrompt()
                .replace(TASK_PLACEHOLDER, task.getId().toString())
                .replace(KEY_PLACEHOLDER, TaskKeyUtils.format(task.getWorkspaceCode(), task.getNumber()))
                .replace(GUIDE_PLACEHOLDER, Path.of(properties.getAgent().getGuidePath()).toAbsolutePath().toString());
        return Mono.fromCallable(() -> prepare(task, prompt))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(plan -> runService.register(plan.run())
                        .flatMap(saved -> directoryService.prepare(task)
                                .onErrorResume(e -> runService.finishIfActive(saved.getId(), AgentRunStatus.FAILED, null,
                                                "Cannot prepare task directory: " + e.getMessage())
                                        .then(Mono.<Path>error(e)))
                                .flatMap(directory -> startProcess(saved, plan, task))))
                .doOnSuccess(run -> log.info("Запущен агент: runId {}, задача {}, pid {}, каталог {}, журнал {}", run.getId(),
                        run.getTaskId(), run.getPid(), run.getDirectoryPath(), run.getLogFile()))
                .doOnError(e -> log.error("Не удалось запустить агента для задачи {}: {}", task.getId(), e.getMessage()));
    }

    private void ensureEnabled() {
        if (!properties.getAgent().isEnabled()) {
            throw new ImpossibleOperationException("Agent launch is disabled", "Запуск агентов отключён в настройках");
        }
    }

    private LaunchPlan prepare(TaskEntity task, String prompt) {
        ensureEnabled();
        AppProperties.Agent agent = properties.getAgent();
        AppProperties.Profile profile = resolveProfile(task.getAgent());
        String effectiveModel = modelFor(profile, task.getAgent(), task.getAgentModel());
        List<String> command = buildCommand(profile, effectiveModel, prompt);
        Instant now = Instant.now();
        Path logFile = Path.of(agent.getLogDir(), "agent-" + task.getId() + "-" + LOG_TIME.format(now) + ".log");
        Path directory = directoryService.pathFor(task);
        AgentRunEntity run = AgentRunEntity.builder()
                .taskId(task.getId())
                .agentId(profile.getId())
                .model(effectiveModel)
                .logFile(logFile.toString().replace(java.io.File.separatorChar, '/'))
                .directoryPath(directory.toString())
                .instanceId(properties.getInstanceId())
                .status(AgentRunStatus.RUNNING)
                .active(true)
                .stopRequested(false)
                .startedAt(now)
                .build();
        return new LaunchPlan(run, command, logFile, profile.getName(), directory);
    }

    /**
     * Стартует процесс для уже зарегистрированного запуска; ошибка старта переводит запуск в {@code FAILED}.
     */
    private Mono<AgentRunEntity> startProcess(AgentRunEntity run, LaunchPlan plan, TaskEntity task) {
        return Mono.fromCallable(() -> processStarter.start(plan.command(), plan.workingDir(), plan.logFile()))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorResume(IOException.class, e -> runService
                        .finishIfActive(run.getId(), AgentRunStatus.FAILED, null, "Cannot start agent: " + e.getMessage())
                        .then(Mono.error(new ImpossibleOperationException("Cannot start agent: " + e.getMessage(),
                                "Не удалось запустить агента: проверьте команду агента " + plan.profileName()
                                        + " в app.agent.profiles"))))
                .flatMap(process -> {
                    registry.register(run.getId(), process);
                    watchExit(run.getId(), process, task);
                    run.setPid(process.pid());
                    return runService.updatePid(run.getId(), process.pid()).thenReturn(run);
                });
    }

    /**
     * По завершении процесса фиксирует итог запуска (уже остановленный запуск не перезаписывается) и выполняет хук
     * {@code after_run}; сбой хука статус не меняет.
     */
    private void watchExit(UUID runId, Process process, TaskEntity task) {
        Mono.fromFuture(process.onExit())
                .flatMap(finished -> {
                    int exitCode = finished.exitValue();
                    return runService.finishIfActive(runId,
                            exitCode == 0 ? AgentRunStatus.SUCCESS : AgentRunStatus.FAILED, exitCode, null);
                })
                .flatMap(updated -> directoryService.afterRun(task)
                        .onErrorResume(e -> {
                            log.warn("Хук after_run задачи {} завершился с ошибкой: {}", task.getId(), e.getMessage());
                            return Mono.empty();
                        })
                        .thenReturn(updated))
                .doFinally(signal -> registry.remove(runId))
                .subscribe(updated -> { },
                        e -> log.error("Не удалось записать завершение запуска агента {}: {}", runId, e.getMessage()));
    }

    /**
     * Модель задачи применяется, только если запускается именно выбранный в задаче агент: при замене агента
     * (выбранный не установлен) модель чужого агента не передаётся. Если модель не выбрана, передаётся явно
     * заданная в конфигурации модель агента по умолчанию ({@code default-model}), иначе агент выбирает модель сам.
     */
    private String modelFor(AppProperties.Profile profile, String agentId, String model) {
        if (StringUtils.hasText(model) && profile.getId().equals(agentId)) {
            return model;
        }
        return profile.getDefaultModel();
    }

    /**
     * Команда запуска: аргументы выбора модели вставляются перед заданием, в задание подставляется текст.
     */
    static List<String> buildCommand(AppProperties.Profile profile, String model, String prompt) {
        List<String> command = new ArrayList<>(profile.getCommand());
        int promptIndex = IntStream.range(0, command.size())
                .filter(i -> command.get(i).contains(PROMPT_PLACEHOLDER)).findFirst().orElse(command.size());
        if (StringUtils.hasText(model) && !profile.getModelArgs().isEmpty()) {
            command.addAll(promptIndex, profile.getModelArgs().stream()
                    .map(part -> part.replace(MODEL_PLACEHOLDER, model)).toList());
        }
        return command.stream().map(part -> part.replace(PROMPT_PLACEHOLDER, prompt)).toList();
    }

    private List<AppProperties.Profile> availableProfiles() {
        return properties.getAgent().getProfiles().stream()
                .filter(profile -> !profile.getCommand().isEmpty()
                        && processStarter.isAvailable(profile.getCommand().get(0)))
                .toList();
    }

    /**
     * Профиль выбранного агента; если он не задан или не установлен — агент по умолчанию.
     */
    private AppProperties.Profile resolveProfile(String agentId) {
        List<AppProperties.Profile> available = availableProfiles();
        return available.stream().filter(profile -> profile.getId().equals(agentId)).findFirst()
                .orElseGet(() -> pickDefault(available));
    }

    private AppProperties.Profile pickDefault(List<AppProperties.Profile> available) {
        String defaultId = properties.getAgent().getDefaultId();
        return available.stream().filter(profile -> profile.getId().equals(defaultId)).findFirst()
                .or(() -> available.stream().findFirst())
                .orElseThrow(() -> new ImpossibleOperationException("No agents installed locally",
                        "Не найден ни один установленный агент (pi, opencode, claude, codex)"));
    }

    /**
     * Подготовленный запуск: строка {@code agent_run} и параметры процесса.
     */
    private record LaunchPlan(AgentRunEntity run, List<String> command, Path logFile, String profileName,
                              Path workingDir) {
    }
}
