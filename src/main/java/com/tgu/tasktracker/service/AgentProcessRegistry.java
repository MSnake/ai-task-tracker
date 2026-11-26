package com.tgu.tasktracker.service;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import com.tgu.tasktracker.config.properties.AppProperties;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Процессы агентов, запущенные этим экземпляром backend. Процессы других экземпляров здесь не видны:
 * их останавливает экземпляр-владелец.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentProcessRegistry {

    private final AppProperties properties;

    private final Map<UUID, Process> processes = new ConcurrentHashMap<>();

    public void register(UUID runId, Process process) {
        processes.put(runId, process);
    }

    public Optional<Process> find(UUID runId) {
        return Optional.ofNullable(processes.get(runId));
    }

    /**
     * Снимок идентификаторов запусков с процессами этого экземпляра.
     */
    public Set<UUID> ids() {
        return Set.copyOf(processes.keySet());
    }

    public void remove(UUID runId) {
        processes.remove(runId);
    }

    /**
     * Завершает процесс агента вместе с потомками и убирает его из реестра. Метод блокирующий (ждёт до
     * {@code app.agent.stop-timeout}), вызывать на {@code boundedElastic}.
     *
     * @return {@code true}, если процесс был в реестре
     */
    public boolean destroy(UUID runId) {
        Process process = processes.remove(runId);
        if (process == null) {
            return false;
        }
        process.descendants().forEach(ProcessHandle::destroy);
        process.destroy();
        try {
            if (!process.waitFor(properties.getAgent().getStopTimeout().toMillis(), TimeUnit.MILLISECONDS)) {
                log.warn("Процесс агента не завершился за {}, принудительное завершение: runId {}",
                        properties.getAgent().getStopTimeout(), runId);
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
        }
        log.info("Процесс агента завершён: runId {}", runId);
        return true;
    }
}
