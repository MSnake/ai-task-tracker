package com.tgu.tasktracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Класс AgentProcessStarter")
class AgentProcessStarterTest {

    @TempDir
    Path dir;

    @Test
    @DisplayName("На Windows pi находится как pi.cmd в PATH")
    void testResolveCmd() throws IOException {
        Path cmd = Files.createFile(dir.resolve("pi.cmd"));

        assertEquals(cmd.toString(), AgentProcessStarter.resolveExecutable("pi", List.of(dir), true));
    }

    @Test
    @DisplayName("Не Windows, путь, явное расширение и ненайденный файл — без изменений")
    void testUnchanged() throws IOException {
        Files.createFile(dir.resolve("pi.cmd"));

        assertEquals("pi", AgentProcessStarter.resolveExecutable("pi", List.of(dir), false));
        assertEquals("pi.cmd", AgentProcessStarter.resolveExecutable("pi.cmd", List.of(dir), true));
        assertEquals("C:/x/pi", AgentProcessStarter.resolveExecutable("C:/x/pi", List.of(dir), true));
        assertEquals("other", AgentProcessStarter.resolveExecutable("other", List.of(dir), true));
    }

    @Test
    @DisplayName("Доступность: Windows ищет .cmd, Linux - исполняемый файл, иначе недоступен")
    void testIsAvailable() throws IOException {
        Files.createFile(dir.resolve("pi.cmd"));
        Path unix = Files.createFile(dir.resolve("codex"));

        assertTrue(AgentProcessStarter.isAvailable("pi", List.of(dir), true));
        assertFalse(AgentProcessStarter.isAvailable("opencode", List.of(dir), true));
        assertFalse(AgentProcessStarter.isAvailable("pi", List.of(dir), false));
        assertTrue(AgentProcessStarter.isAvailable("codex", List.of(dir), true) == false);
        if (unix.toFile().setExecutable(true)) {
            assertTrue(AgentProcessStarter.isAvailable("codex", List.of(dir), false));
        }
    }
}
