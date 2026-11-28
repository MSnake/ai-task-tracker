package com.tgu.tasktracker.controller;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.mapper.function.AgentRunResultMapper;
import com.tgu.tasktracker.model.response.AgentRunResponseDto;
import com.tgu.tasktracker.model.response.AgentStopAllResponseDto;
import com.tgu.tasktracker.service.AgentLogService;
import com.tgu.tasktracker.service.AgentRunService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Запуски агентов: список, карточка, лог и остановка.
 */
@RestController
@RequestMapping("/api/v1/agent/run")
@RequiredArgsConstructor
@Tag(name = "Запуски агентов")
public class AgentRunController {

    private final AgentRunService runService;
    private final AgentLogService logService;
    private final AgentRunResultMapper resultMapper;

    @GetMapping
    @Operation(summary = "Запуски агентов, новые сверху; фильтры по задаче, статусу и признаку активности")
    public Flux<AgentRunResponseDto> list(@RequestParam(required = false) UUID taskId,
                                          @RequestParam(required = false) AgentRunStatus status,
                                          @RequestParam(required = false) Boolean active) {
        return runService.list(taskId, status, active).map(resultMapper::viewToResponseDto);
    }

    @PostMapping("/stop-all")
    @Operation(summary = "Аварийная остановка: остановить все активные запуски агентов (запуски других экземпляров останавливают их владельцы)")
    public Mono<AgentStopAllResponseDto> stopAll() {
        return runService.stopAll().map(count -> AgentStopAllResponseDto.builder().stopped(count).build());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Запуск агента по идентификатору")
    public Mono<AgentRunResponseDto> get(@PathVariable UUID id) {
        return runService.get(id).map(resultMapper::viewToResponseDto);
    }

    @GetMapping(value = "/{id}/log", produces = "text/plain;charset=UTF-8")
    @Operation(summary = "Хвост журнала запуска (последние tail КБ, по умолчанию app.agent.log-tail-kb)")
    public Mono<String> log(@PathVariable UUID id, @RequestParam(required = false) Integer tail) {
        return logService.readTail(id, tail);
    }

    @PostMapping("/{id}/stop")
    @Operation(summary = "Остановить активный запуск агента; запуск другого экземпляра останавливает его владелец")
    public Mono<AgentRunResponseDto> stop(@PathVariable UUID id) {
        return runService.stop(id).map(resultMapper::viewToResponseDto);
    }
}
