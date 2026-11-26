package com.tgu.tasktracker.service;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.IntStream;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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

    private final AppProperties properties;
    private final TaskBoardService boardService;
    private final AgentProcessStarter processStarter;
    private final AgentRunEntityService runService;
    private final AgentProcessRegistry registry;

    /**
     * Запускает агента для одной задачи; задача с меткой Manual отклоняется.
     */
    public Mono<AgentRunEntity> runForTask(UUID taskId) {
        return boardService.getTaskForAgent(taskId)
                .flatMap(task -> launch(taskId, task.getAgent(), task.getAgentModel(), properties.getAgent().getTaskPrompt()
                        .replace(TASK_PLACEHOLDER, taskId.toString())));
    }

    /**
     * Запускает агента для всех задач без метки Manual.
     */
    public Mono<AgentRunEntity> runForAll() {
        return Mono.defer(() -> launch(null, null, null, properties.getAgent().getAllPrompt()));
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

    private Mono<AgentRunEntity> launch(UUID taskId, String agentId, String model, String prompt) {
        return Mono.fromCallable(() -> prepare(taskId, agentId, model, prompt))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(plan -> runService.register(plan.run()).flatMap(saved -> startProcess(saved, plan)))
                .doOnSuccess(run -> log.info("Запущен агент: runId {}, задача {}, pid {}, журнал {}", run.getId(),
                        run.getTaskId(), run.getPid(), run.getLogFile()))
                .doOnError(e -> log.error("Не удалось запустить агента для {}: {}", taskId, e.getMessage()));
    }

    private LaunchPlan prepare(UUID taskId, String agentId, String model, String prompt) {
        AppProperties.Agent agent = properties.getAgent();
        if (!agent.isEnabled()) {
            throw new ImpossibleOperationException("Agent launch is disabled", "Запуск агентов отключён в настройках");
        }
        AppProperties.Profile profile = resolveProfile(agentId);
        String effectiveModel = modelFor(profile, agentId, model);
        List<String> command = buildCommand(profile, effectiveModel, prompt);
        Instant now = Instant.now();
        Path logFile = Path.of(agent.getLogDir(), "agent-" + (Objects.isNull(taskId) ? "all" : taskId) + "-"
                + LOG_TIME.format(now) + ".log");
        AgentRunEntity run = AgentRunEntity.builder()
                .taskId(taskId)
                .agentId(profile.getId())
                .model(effectiveModel)
                .logFile(logFile.toString().replace(java.io.File.separatorChar, '/'))
                .instanceId(properties.getInstanceId())
                .status(AgentRunStatus.RUNNING)
                .active(true)
                .stopRequested(false)
                .startedAt(now)
                .build();
        return new LaunchPlan(run, command, logFile, profile.getName(), Path.of(agent.getWorkingDir()));
    }

    /**
     * Стартует процесс для уже зарегистрированного запуска; ошибка старта переводит запуск в {@code FAILED}.
     */
    private Mono<AgentRunEntity> startProcess(AgentRunEntity run, LaunchPlan plan) {
        return Mono.fromCallable(() -> processStarter.start(plan.command(), plan.workingDir(), plan.logFile()))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorResume(IOException.class, e -> runService
                        .finishIfActive(run.getId(), AgentRunStatus.FAILED, null, "Cannot start agent: " + e.getMessage())
                        .then(Mono.error(new ImpossibleOperationException("Cannot start agent: " + e.getMessage(),
                                "Не удалось запустить агента: проверьте команду агента " + plan.profileName()
                                        + " в app.agent.profiles"))))
                .flatMap(process -> {
                    registry.register(run.getId(), process);
                    watchExit(run.getId(), process);
                    run.setPid(process.pid());
                    return runService.updatePid(run.getId(), process.pid()).thenReturn(run);
                });
    }

    /**
     * По завершении процесса фиксирует итог запуска; уже остановленный запуск не перезаписывается.
     */
    private void watchExit(UUID runId, Process process) {
        Mono.fromFuture(process.onExit())
                .flatMap(finished -> {
                    int exitCode = finished.exitValue();
                    return runService.finishIfActive(runId,
                            exitCode == 0 ? AgentRunStatus.SUCCESS : AgentRunStatus.FAILED, exitCode, null);
                })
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
