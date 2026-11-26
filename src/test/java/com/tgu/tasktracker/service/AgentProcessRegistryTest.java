package com.tgu.tasktracker.service;

import static com.tgu.tasktracker.TestHelper.RUN_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import com.tgu.tasktracker.config.properties.AppProperties;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Класс AgentProcessRegistry")
class AgentProcessRegistryTest {

    private final AppProperties properties = new AppProperties();
    private final AgentProcessRegistry registry = new AgentProcessRegistry(properties);
    private final Process process = mock(Process.class);
    private final ProcessHandle child = mock(ProcessHandle.class);

    @Test
    @DisplayName("destroy неизвестного запуска возвращает false и ничего не завершает")
    void testDestroyUnknown() {
        assertFalse(registry.destroy(RUN_ID));
        verify(process, never()).destroy();
    }

    @Test
    @DisplayName("destroy завершает потомков и процесс, убирает запуск из реестра")
    void testDestroyGracefully() throws InterruptedException {
        when(process.descendants()).thenReturn(Stream.of(child));
        when(process.waitFor(anyLong(), any(TimeUnit.class))).thenReturn(true);
        registry.register(RUN_ID, process);

        assertTrue(registry.destroy(RUN_ID));

        verify(child).destroy();
        verify(process).destroy();
        verify(process, never()).destroyForcibly();
        assertTrue(registry.find(RUN_ID).isEmpty());
        assertTrue(registry.ids().isEmpty());
    }

    @Test
    @DisplayName("destroy принудительно завершает процесс, если он не остановился за stop-timeout")
    void testDestroyForcibly() throws InterruptedException {
        when(process.descendants()).thenReturn(Stream.of(child), Stream.of(child));
        when(process.waitFor(anyLong(), any(TimeUnit.class))).thenReturn(false);
        registry.register(RUN_ID, process);

        assertTrue(registry.destroy(RUN_ID));

        verify(child).destroyForcibly();
        verify(process).destroyForcibly();
    }

    @Test
    @DisplayName("ids возвращает снимок: его изменение не влияет на реестр")
    void testIdsIsSnapshot() {
        registry.register(RUN_ID, process);

        Set<UUID> ids = registry.ids();
        assertEquals(Set.of(RUN_ID), ids);
        registry.remove(RUN_ID);

        assertEquals(Set.of(RUN_ID), ids);
        assertTrue(registry.ids().isEmpty());
    }
}
