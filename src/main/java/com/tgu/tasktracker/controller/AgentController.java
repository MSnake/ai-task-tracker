package com.tgu.tasktracker.controller;

import java.util.UUID;

import com.tgu.tasktracker.mapper.entity.AgentRunEntityMapper;
import com.tgu.tasktracker.model.response.AgentBatchRunResponseDto;
import com.tgu.tasktracker.model.response.AgentDispatcherResponseDto;
import com.tgu.tasktracker.model.response.AgentModelResponseDto;
import com.tgu.tasktracker.model.response.AgentResponseDto;
import com.tgu.tasktracker.model.response.AgentRunResponseDto;
import com.tgu.tasktracker.service.AgentDispatcher;
import com.tgu.tasktracker.service.AgentLaunchService;
import com.tgu.tasktracker.service.AgentModelService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Запуск ИИ-агентов и список их моделей LLM.
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Агенты")
public class AgentController {

    private final AgentLaunchService launchService;
    private final AgentRunEntityMapper runMapper;
    private final AgentModelService modelService;
    private final AgentDispatcher dispatcher;

    @GetMapping("/agent")
    @Operation(summary = "Агенты, установленные локально; помечен агент по умолчанию")
    public Flux<AgentResponseDto> listAgents() {
        return Mono.zip(launchService.listAvailable(), launchService.defaultAgentId())
                .flatMapMany(tuple -> Flux.fromIterable(tuple.getT1().stream()
                        .map(profile -> AgentResponseDto.builder().id(profile.getId()).name(profile.getName())
                                .isDefault(profile.getId().equals(tuple.getT2())).build())
                        .toList()));
    }

    @GetMapping("/agent/{id}/model")
    @Operation(summary = "Модели LLM установленного агента; помечена модель агента по умолчанию")
    public Flux<AgentModelResponseDto> listModels(@PathVariable String id) {
        return modelService.getModels(id).flatMapMany(agentModels -> Flux.fromIterable(agentModels.models().stream()
                .map(model -> AgentModelResponseDto.builder().id(model)
                        .isDefault(model.equals(agentModels.defaultModel())).build())
                .toList()));
    }

    @GetMapping("/agent/dispatcher")
    @Operation(summary = "Состояние диспетчера автозапуска агентов на этом экземпляре")
    public Mono<AgentDispatcherResponseDto> dispatcherStatus() {
        return Mono.fromSupplier(dispatcher::status).map(status -> AgentDispatcherResponseDto.builder()
                .enabled(status.enabled())
                .interval(status.interval().toString())
                .lastTickAt(status.lastTickAt())
                .build());
    }

    @PostMapping("/agent/run")
    @Operation(summary = "Пакетный запуск агентов: по агенту на каждую подходящую задачу рабочей области (или всех областей), "
            + "не больше лимита одновременных запусков")
    public Mono<AgentBatchRunResponseDto> runBatch(@RequestParam(required = false) String workspaceCode) {
        return launchService.runBatch(workspaceCode).map(result -> AgentBatchRunResponseDto.builder()
                .runs(result.runs().stream().map(runMapper::entityToResponseDto).toList())
                .eligible(result.eligible())
                .started(result.runs().size())
                .failed(result.failed())
                .skippedByLimit(result.skippedByLimit())
                .build());
    }

    @PostMapping("/task/{id}/agent/run")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Запустить агента для выполнения или продолжения задачи (кроме задач с ручным исполнением)")
    public Mono<AgentRunResponseDto> runForTask(@PathVariable UUID id) {
        return launchService.runForTask(id).map(runMapper::entityToResponseDto);
    }
}
