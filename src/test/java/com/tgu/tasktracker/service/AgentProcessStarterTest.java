package com.tgu.tasktracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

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

    @Test
    @DisplayName("capture возвращает вывод команды")
    void testCapture() throws IOException {
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();

        String output = new AgentProcessStarter().capture(List.of(javaBin, "-version"), Duration.ofSeconds(30));

        assertTrue(output.toLowerCase().contains("version"));
    }

    @Test
    @DisplayName("capture прерывает команду по таймауту")
    void testCaptureTimeout() {
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();

        assertThrows(IOException.class,
                () -> new AgentProcessStarter().capture(List.of(javaBin, "-version"), Duration.ofMillis(1)));
    }

    @Test
    @DisplayName("capture: несуществующая команда -> IOException")
    void testCaptureMissingCommand() {
        assertThrows(IOException.class, () -> new AgentProcessStarter().capture(
                List.of("definitely-not-existing-command-xyz"), Duration.ofSeconds(5)));
    }

    @Test
    @DisplayName("execute выполняет команду в каталоге с переменными окружения и возвращает вывод")
    void testExecute() throws IOException {
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Path source = Files.writeString(dir.resolve("Env.java"),
                "public class Env { public static void main(String[] a) { System.out.println(\"KEY=\" + System.getenv(\"TASK_KEY\")"
                        + " + \";CWD=\" + new java.io.File(\".\").getAbsoluteFile().getParentFile().getName()); } }");

        String output = new AgentProcessStarter().execute(List.of(javaBin, source.toString()), dir,
                Map.of("TASK_KEY", "TEAM-1"), Duration.ofSeconds(60));

        assertTrue(output.contains("KEY=TEAM-1"));
        assertTrue(output.contains("CWD=" + dir.getFileName()));
    }

    @Test
    @DisplayName("execute: ненулевой код выхода -> IOException")
    void testExecuteFailure() {
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();

        assertThrows(IOException.class, () -> new AgentProcessStarter().execute(
                List.of(javaBin, "--definitely-no-such-option"), dir, Map.of(), Duration.ofSeconds(30)));
    }

    @Test
    @DisplayName("execute: зависшая команда убивается по таймауту")
    void testExecuteTimeout() throws IOException {
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Path source = Files.writeString(dir.resolve("Sleep.java"),
                "public class Sleep { public static void main(String[] a) throws Exception { Thread.sleep(120000); } }");
        long started = System.nanoTime();

        assertThrows(IOException.class, () -> new AgentProcessStarter().execute(
                List.of(javaBin, source.toString()), dir, Map.of(), Duration.ofSeconds(4)));

        assertTrue(Duration.ofNanos(System.nanoTime() - started).toSeconds() < 30);
    }
}
