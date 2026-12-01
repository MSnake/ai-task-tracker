package com.tgu.tasktracker.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Кэш «номер строки лога → когда бэкенд впервые её увидел» на активный запуск агента. {@code pi} не кладёт время в
 * каждое событие JSON-потока, поэтому временем строки считается момент первого наблюдения при чтении лога; это не
 * время самого события, а приближение с точностью до интервала опроса лога. Запись для запуска удаляется, когда он
 * завершается ({@link #evict}), чтобы состояние не росло неограниченно.
 */
@Component
@RequiredArgsConstructor
public class AgentLogLineTimestamps {

    private final Clock clock;

    private final Map<UUID, Map<Integer, Instant>> seen = new ConcurrentHashMap<>();

    /**
     * Время первого наблюдения строки {@code lineIndex} запуска {@code runId}; при первом обращении фиксирует
     * текущее время, при повторных — возвращает то же значение.
     */
    public Instant firstSeen(UUID runId, int lineIndex) {
        return seen.computeIfAbsent(runId, id -> new ConcurrentHashMap<>())
                .computeIfAbsent(lineIndex, index -> clock.instant());
    }

    /**
     * Удаляет все запомненные времена строк завершённого запуска.
     */
    public void evict(UUID runId) {
        seen.remove(runId);
    }
}
