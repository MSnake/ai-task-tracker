package com.tgu.tasktracker.controller;

import java.util.UUID;

import com.tgu.tasktracker.model.response.AgentRunResponseDto;
import com.tgu.tasktracker.service.AgentLaunchService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/**
 * Запуск ИИ-агентов.
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Агенты")
public class AgentController {

    private final AgentLaunchService launchService;

    @PostMapping("/agent/run")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Запустить агента для всех задач без метки Manual")
    public Mono<AgentRunResponseDto> runForAll() {
        return launchService.runForAll();
    }

    @PostMapping("/task/{id}/agent/run")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Запустить агента для выполнения или продолжения задачи (кроме задач с меткой Manual)")
    public Mono<AgentRunResponseDto> runForTask(@PathVariable UUID id) {
        return launchService.runForTask(id);
    }
}
