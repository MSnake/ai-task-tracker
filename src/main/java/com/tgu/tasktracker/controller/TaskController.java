package com.tgu.tasktracker.controller;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.mapper.entity.TaskEntityMapper;
import com.tgu.tasktracker.mapper.function.TaskResultMapper;
import com.tgu.tasktracker.model.request.TaskRequestDto;
import com.tgu.tasktracker.model.request.TaskSolutionRequestDto;
import com.tgu.tasktracker.model.request.TaskStatusRequestDto;
import com.tgu.tasktracker.model.response.TaskResponseDto;
import com.tgu.tasktracker.service.ActorType;
import com.tgu.tasktracker.service.TaskBoardService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Задачи канбан-доски.
 */
@RestController
@RequestMapping("/api/v1/task")
@RequiredArgsConstructor
@Tag(name = "Задачи")
public class TaskController {

    private final TaskBoardService boardService;
    private final TaskEntityMapper mapper;
    private final TaskResultMapper resultMapper;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Создать задачу (по умолчанию в статусе BACKLOG)")
    public Mono<TaskResponseDto> create(@RequestBody TaskRequestDto request) {
        return Mono.deferContextual(Mono::just)
                .flatMap(ctx -> boardService.createTask(mapper.requestDtoToEntity(request), ActorType.HUMAN))
                .map(mapper::entityToResponseDto);
    }

    @GetMapping
    @Operation(summary = "Список задач, опционально с фильтром по статусу")
    public Flux<TaskResponseDto> findAll(@RequestParam(required = false) TaskStatus status) {
        return boardService.listTasks(status).map(resultMapper::summaryToResponseDto);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Задача с журналом вопросов-ответов")
    public Mono<TaskResponseDto> findById(@PathVariable UUID id) {
        return boardService.getTask(id).map(resultMapper::detailsToResponseDto);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Редактировать задачу")
    public Mono<TaskResponseDto> update(@PathVariable UUID id, @RequestBody TaskRequestDto request) {
        return Mono.deferContextual(Mono::just)
                .flatMap(ctx -> boardService.updateTask(id, mapper.requestDtoToEntity(request)))
                .map(mapper::entityToResponseDto);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Сменить статус задачи (допустим переход в любой статус)")
    public Mono<TaskResponseDto> changeStatus(@PathVariable UUID id, @RequestBody TaskStatusRequestDto request) {
        return boardService.changeStatus(id, request.getStatus(), ActorType.HUMAN).map(mapper::entityToResponseDto);
    }

    @PutMapping("/{id}/solution")
    @Operation(summary = "Записать решение задачи (Markdown)")
    public Mono<TaskResponseDto> setSolution(@PathVariable UUID id, @RequestBody TaskSolutionRequestDto request) {
        return boardService.setSolution(id, request.getSolution()).map(mapper::entityToResponseDto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Удалить задачу вместе с вопросами")
    public Mono<Void> delete(@PathVariable UUID id) {
        return boardService.deleteTask(id);
    }
}
