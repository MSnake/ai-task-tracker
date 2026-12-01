package com.tgu.tasktracker.service;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;
import com.tgu.tasktracker.utils.AgentLogRenderer;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Чтение хвоста журнала запуска агента с (общего) диска. Путь к файлу берётся только из БД. Для профиля
 * с {@code log-format: PI_JSON} сырой лог разбирается {@link AgentLogRenderer} в читаемый текст с временем
 * первого наблюдения каждой строки ({@link AgentLogLineTimestamps}).
 */
@Service
@RequiredArgsConstructor
public class AgentLogService {

    private static final int MIN_TAIL_KB = 1;
    private static final int MAX_TAIL_KB = 2048;
    private static final int BYTES_IN_KB = 1024;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    private final AgentRunEntityService runService;
    private final AppProperties properties;
    private final AgentLogLineTimestamps timestamps;

    /**
     * Последние {@code tailKb} КБ журнала запуска; {@code null} — размер из {@code app.agent.log-tail-kb}.
     * Если файла нет, возвращается пустая строка.
     */
    public Mono<String> readTail(UUID runId, Integer tailKb) {
        int kb = Objects.isNull(tailKb) ? properties.getAgent().getLogTailKb() : tailKb;
        if (kb < MIN_TAIL_KB || kb > MAX_TAIL_KB) {
            return Mono.error(new ValidationException("Invalid log tail size: " + kb,
                    "Размер хвоста лога должен быть от " + MIN_TAIL_KB + " до " + MAX_TAIL_KB + " КБ"));
        }
        return runService.getById(runId)
                .flatMap(run -> Mono.fromCallable(() -> buildTail(run, kb * BYTES_IN_KB))
                        .subscribeOn(Schedulers.boundedElastic()));
    }

    private String buildTail(AgentRunEntity run, int maxBytes) throws IOException {
        Path file = Path.of(run.getLogFile());
        if (!Files.isRegularFile(file)) {
            return "";
        }
        if (formatFor(run.getAgentId()) == AppProperties.LogFormat.PI_JSON) {
            return renderPiJson(run, file, maxBytes);
        }
        return readTail(file, maxBytes);
    }

    private AppProperties.LogFormat formatFor(String agentId) {
        return properties.getAgent().getProfiles().stream()
                .filter(profile -> Objects.equals(profile.getId(), agentId))
                .findFirst()
                .map(AppProperties.Profile::getLogFormat)
                .orElse(AppProperties.LogFormat.TEXT);
    }

    private String renderPiJson(AgentRunEntity run, Path file, int maxBytes) throws IOException {
        // файл активного запуска может заканчиваться недописанным многобайтовым символом (агент ещё пишет);
        // Files.readString на таком бросит MalformedInputException, поэтому декодируем лениво (замена на U+FFFD)
        String raw = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        List<AgentLogRenderer.RenderedEntry> entries = AgentLogRenderer.render(raw);
        StringBuilder rendered = new StringBuilder();
        for (AgentLogRenderer.RenderedEntry entry : entries) {
            String time = TIME_FORMAT.format(timestamps.firstSeen(run.getId(), entry.lineIndex()));
            rendered.append('[').append(time).append("] ").append(entry.text()).append('\n');
        }
        if (!Boolean.TRUE.equals(run.getActive())) {
            timestamps.evict(run.getId());
        }
        return trimToTailBytes(rendered.toString(), maxBytes);
    }

    private static String readTail(Path file, int maxBytes) throws IOException {
        try (RandomAccessFile reader = new RandomAccessFile(file.toFile(), "r")) {
            long size = reader.length();
            long start = Math.max(0, size - maxBytes);
            byte[] bytes = new byte[(int) (size - start)];
            reader.seek(start);
            reader.readFully(bytes);
            return decodeTail(bytes, start == 0);
        }
    }

    private static String trimToTailBytes(String text, int maxBytes) {
        byte[] all = text.getBytes(StandardCharsets.UTF_8);
        int start = Math.max(0, all.length - maxBytes);
        return decodeTail(Arrays.copyOfRange(all, start, all.length), start == 0);
    }

    private static String decodeTail(byte[] bytes, boolean fromStart) {
        int skip = 0;
        if (!fromStart) {
            while (skip < bytes.length && (bytes[skip] & 0xC0) == 0x80) {
                skip++;
            }
        }
        return new String(Arrays.copyOfRange(bytes, skip, bytes.length), StandardCharsets.UTF_8);
    }
}
