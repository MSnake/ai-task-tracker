package com.tgu.tasktracker.service;

import static com.tgu.tasktracker.TestHelper.RUN_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Класс AgentLogLineTimestamps")
class AgentLogLineTimestampsTest {

    private final Instant t1 = Instant.parse("2026-12-01T10:00:00Z");
    private final Instant t2 = Instant.parse("2026-12-01T10:00:05Z");
    private final Clock clock = mock(Clock.class);
    private final AgentLogLineTimestamps timestamps = new AgentLogLineTimestamps(clock);

    @Test
    @DisplayName("Время строки фиксируется при первом обращении и не меняется при повторных")
    void testStableAcrossCalls() {
        when(clock.instant()).thenReturn(t1);
        assertEquals(t1, timestamps.firstSeen(RUN_ID, 3));

        when(clock.instant()).thenReturn(t2);
        assertEquals(t1, timestamps.firstSeen(RUN_ID, 3));
    }

    @Test
    @DisplayName("Разные строки одного запуска и запуски не пересекаются")
    void testDoesNotMixLinesOrRuns() {
        UUID other = UUID.randomUUID();
        when(clock.instant()).thenReturn(t1);
        timestamps.firstSeen(RUN_ID, 0);
        when(clock.instant()).thenReturn(t2);

        assertEquals(t2, timestamps.firstSeen(RUN_ID, 1));
        assertEquals(t2, timestamps.firstSeen(other, 0));
    }

    @Test
    @DisplayName("evict убирает запуск: следующее обращение фиксирует новое время")
    void testEvictForgetsRun() {
        when(clock.instant()).thenReturn(t1);
        timestamps.firstSeen(RUN_ID, 0);

        timestamps.evict(RUN_ID);
        when(clock.instant()).thenReturn(t2);

        assertEquals(t2, timestamps.firstSeen(RUN_ID, 0));
    }
}
