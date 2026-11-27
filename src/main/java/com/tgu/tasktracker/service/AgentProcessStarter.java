package com.tgu.tasktracker.service;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Component;

/**
 * Запуск процесса агента без shell; вывод процесса пишется в файл журнала.
 */
@Component
public class AgentProcessStarter {

    private static final List<String> WINDOWS_EXTENSIONS = List.of(".exe", ".cmd", ".bat");

    /**
     * Запускает команду в рабочем каталоге; вывод (stdout и stderr) уходит в {@code logFile}.
     */
    public Process start(List<String> command, Path workingDir, Path logFile) throws IOException {
        Files.createDirectories(logFile.toAbsolutePath().getParent());
        boolean windows = isWindows();
        List<String> resolved = new ArrayList<>(command);
        resolved.set(0, resolveExecutable(command.get(0), pathDirs(), windows));
        return new ProcessBuilder(resolved)
                .directory(workingDir.toFile())
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(logFile.toFile()))
                .redirectInput(ProcessBuilder.Redirect.from(new File(windows ? "NUL" : "/dev/null")))
                .start();
    }


    /**
     * Выполняет короткую команду и возвращает её вывод (stdout и stderr); по истечении {@code timeout} процесс
     * принудительно завершается. Вывод идёт через временный файл, поэтому зависший процесс не блокирует чтение.
     */
    public String capture(List<String> command, Duration timeout) throws IOException {
        Path output = Files.createTempFile("agent-capture-", ".txt");
        try {
            List<String> resolved = new ArrayList<>(command);
            resolved.set(0, resolveExecutable(command.get(0), pathDirs(), isWindows()));
            Process process = new ProcessBuilder(resolved)
                    .redirectErrorStream(true)
                    .redirectOutput(output.toFile())
                    .redirectInput(ProcessBuilder.Redirect.from(new File(isWindows() ? "NUL" : "/dev/null")))
                    .start();
            try {
                if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                    process.destroyForcibly();
                    throw new IOException("Command timed out after " + timeout + ": " + command.get(0));
                }
            } catch (InterruptedException e) {
                process.destroyForcibly();
                Thread.currentThread().interrupt();
                throw new IOException("Command interrupted: " + command.get(0), e);
            }
            return Files.readString(output, StandardCharsets.UTF_8);
        } finally {
            Files.deleteIfExists(output);
        }
    }

    /**
     * Выполняет команду (хук) в каталоге с дополнительными переменными окружения без shell и возвращает её вывод. Ненулевой
     * код выхода — {@link IOException}; по истечении {@code timeout} процесс и его потомки принудительно завершаются.
     */
    public String execute(List<String> command, Path workingDir, Map<String, String> env, Duration timeout) throws IOException {
        Path output = Files.createTempFile("agent-hook-", ".txt");
        try {
            boolean windows = isWindows();
            List<String> resolved = new ArrayList<>(command);
            resolved.set(0, resolveExecutable(command.get(0), pathDirs(), windows));
            ProcessBuilder builder = new ProcessBuilder(resolved)
                    .directory(workingDir.toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(output.toFile())
                    .redirectInput(ProcessBuilder.Redirect.from(new File(windows ? "NUL" : "/dev/null")));
            builder.environment().putAll(env);
            Process process = builder.start();
            try {
                if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                    process.descendants().forEach(ProcessHandle::destroyForcibly);
                    process.destroyForcibly();
                    throw new IOException("Command timed out after " + timeout + ": " + command.get(0));
                }
            } catch (InterruptedException e) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                Thread.currentThread().interrupt();
                throw new IOException("Command interrupted: " + command.get(0), e);
            }
            String text = Files.readString(output, StandardCharsets.UTF_8);
            if (process.exitValue() != 0) {
                String tail = text.length() > 500 ? text.substring(text.length() - 500) : text;
                throw new IOException("Command " + command.get(0) + " exited with code " + process.exitValue() + ": " + tail.trim());
            }
            return text;
        } finally {
            Files.deleteIfExists(output);
        }
    }

    /**
     * На Windows ищет исполняемый файл в PATH с расширениями .exe/.cmd/.bat (например, {@code pi} → {@code pi.cmd}),
     * потому что {@link ProcessBuilder} сам запускает только .exe. Иначе возвращает имя без изменений.
     */
    static String resolveExecutable(String name, List<Path> pathDirs, boolean windows) {
        if (!windows || name.contains("/") || name.contains("\\")
                || WINDOWS_EXTENSIONS.stream().anyMatch(name.toLowerCase(Locale.ROOT)::endsWith)) {
            return name;
        }
        for (String extension : WINDOWS_EXTENSIONS) {
            for (Path dir : pathDirs) {
                Path candidate = dir.resolve(name + extension);
                if (Files.isRegularFile(candidate)) {
                    return candidate.toString();
                }
            }
        }
        return name;
    }

    /**
     * Установлен ли исполняемый файл локально (в PATH или по указанному пути).
     */
    public boolean isAvailable(String executable) {
        return isAvailable(executable, pathDirs(), isWindows());
    }

    static boolean isAvailable(String name, List<Path> pathDirs, boolean windows) {
        if (name.contains("/") || name.contains("\\")) {
            return Files.isRegularFile(Path.of(name));
        }
        List<String> names = new ArrayList<>();
        if (windows) {
            WINDOWS_EXTENSIONS.forEach(extension -> names.add(name + extension));
            if (WINDOWS_EXTENSIONS.stream().anyMatch(name.toLowerCase(Locale.ROOT)::endsWith)) {
                names.add(name);
            }
        } else {
            names.add(name);
        }
        return pathDirs.stream().anyMatch(dir -> names.stream().anyMatch(candidate -> {
            Path file = dir.resolve(candidate);
            return Files.isRegularFile(file) && (windows || Files.isExecutable(file));
        }));
    }

    private List<Path> pathDirs() {
        String path = System.getenv("PATH");
        if (Objects.isNull(path) || path.isBlank()) {
            return List.of();
        }
        List<Path> dirs = new ArrayList<>();
        for (String part : path.split(File.pathSeparator)) {
            if (!part.isBlank()) {
                try {
                    dirs.add(Path.of(part.trim()));
                } catch (RuntimeException ignored) {
                    // некорректный элемент PATH пропускается
                }
            }
        }
        return dirs;
    }

    private boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }
}
