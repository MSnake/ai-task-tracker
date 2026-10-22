package com.tgu.tasktracker.service;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.model.response.AgentRunResponseDto;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Запуск ИИ-агентов для работы над задачами. Команда берётся только из конфигурации {@code app.agent.profiles},
 * в неё подставляется задание; пользовательский ввод в команду не попадает (только UUID задачи).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentLaunchService {

    private static final DateTimeFormatter LOG_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
            .withZone(ZoneOffset.UTC);
    private static final String PROMPT_PLACEHOLDER = "{prompt}";
    private static final String TASK_PLACEHOLDER = "{taskId}";

    private final AppProperties properties;
    private final TaskBoardService boardService;
    private final AgentProcessStarter processStarter;

    /** Запущенные агенты: ключ — задача, для запуска по всем задачам — {@link #ALL}. */
    private final Map<UUID, Process> running = new ConcurrentHashMap<>();

    private static final UUID ALL = new UUID(0, 0);

    /**
     * Запускает агента для одной задачи; задача с меткой Manual отклоняется.
     */
    public Mono<AgentRunResponseDto> runForTask(UUID taskId) {
        return boardService.getTaskForAgent(taskId)
                .flatMap(task -> launch(taskId, task.getAgent(), properties.getAgent().getTaskPrompt()
                        .replace(TASK_PLACEHOLDER, taskId.toString())));
    }

    /**
     * Запускает агента для всех задач без метки Manual.
     */
    public Mono<AgentRunResponseDto> runForAll() {
        return Mono.defer(() -> launch(ALL, null, properties.getAgent().getAllPrompt()));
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

    private Mono<AgentRunResponseDto> launch(UUID key, String agentId, String prompt) {
        return Mono.fromCallable(() -> start(key, agentId, prompt))
                .subscribeOn(Schedulers.boundedElastic())
                .doOnSuccess(run -> log.info("Запущен агент: задача {}, pid {}, журнал {}", run.getTaskId(),
                        run.getPid(), run.getLogFile()))
                .doOnError(e -> log.error("Не удалось запустить агента для {}: {}", key, e.getMessage()));
    }

    private AgentRunResponseDto start(UUID key, String agentId, String prompt) throws IOException {
        AppProperties.Agent agent = properties.getAgent();
        if (!agent.isEnabled()) {
            throw new ImpossibleOperationException("Agent launch is disabled", "Запуск агентов отключён в настройках");
        }
        synchronized (running) {
            Process existing = running.get(key);
            if (Objects.nonNull(existing) && existing.isAlive()) {
                throw new ImpossibleOperationException("Agent is already running for " + key,
                        "Агент уже запущен и ещё работает");
            }
            AppProperties.Profile profile = resolveProfile(agentId);
            List<String> command = profile.getCommand().stream()
                    .map(part -> part.replace(PROMPT_PLACEHOLDER, prompt)).toList();
            Instant now = Instant.now();
            Path logFile = Path.of(agent.getLogDir(), "agent-" + (key.equals(ALL) ? "all" : key) + "-"
                    + LOG_TIME.format(now) + ".log");
            Process process;
            try {
                process = processStarter.start(command, Path.of(agent.getWorkingDir()), logFile);
            } catch (IOException e) {
                throw new ImpossibleOperationException("Cannot start agent: " + e.getMessage(),
                        "Не удалось запустить агента: проверьте команду агента " + profile.getName() + " в app.agent.profiles");
            }
            running.put(key, process);
            return AgentRunResponseDto.builder()
                    .taskId(key.equals(ALL) ? null : key)
                    .pid(process.pid())
                    .startedAt(now)
                    .logFile(logFile.toString().replace(java.io.File.separatorChar, '/'))
                    .build();
        }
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
}
