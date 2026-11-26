package com.tgu.tasktracker.service;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Чтение хвоста журнала запуска агента с (общего) диска. Путь к файлу берётся только из БД.
 */
@Service
@RequiredArgsConstructor
public class AgentLogService {

    private static final int MIN_TAIL_KB = 1;
    private static final int MAX_TAIL_KB = 2048;
    private static final int BYTES_IN_KB = 1024;

    private final AgentRunEntityService runService;
    private final AppProperties properties;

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
                .flatMap(run -> Mono.fromCallable(() -> readTail(Path.of(run.getLogFile()), kb * BYTES_IN_KB))
                        .subscribeOn(Schedulers.boundedElastic()));
    }

    private static String readTail(Path file, int maxBytes) throws IOException {
        if (!Files.isRegularFile(file)) {
            return "";
        }
        try (RandomAccessFile reader = new RandomAccessFile(file.toFile(), "r")) {
            long size = reader.length();
            long start = Math.max(0, size - maxBytes);
            byte[] bytes = new byte[(int) (size - start)];
            reader.seek(start);
            reader.readFully(bytes);
            int skip = 0;
            if (start > 0) {
                while (skip < bytes.length && (bytes[skip] & 0xC0) == 0x80) {
                    skip++;
                }
            }
            return new String(Arrays.copyOfRange(bytes, skip, bytes.length), StandardCharsets.UTF_8);
        }
    }
}
