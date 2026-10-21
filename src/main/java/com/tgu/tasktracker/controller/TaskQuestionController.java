package com.tgu.tasktracker.controller;

import java.util.UUID;

import com.tgu.tasktracker.mapper.entity.TaskQuestionEntityMapper;
import com.tgu.tasktracker.model.request.TaskAnswerRequestDto;
import com.tgu.tasktracker.model.request.TaskQuestionRequestDto;
import com.tgu.tasktracker.model.response.TaskQuestionResponseDto;
import com.tgu.tasktracker.service.TaskBoardService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/**
 * Журнал вопросов-ответов задачи.
 */
@RestController
@RequestMapping("/api/v1/task/{taskId}/question")
@RequiredArgsConstructor
@Tag(name = "Вопросы задачи")
public class TaskQuestionController {

    private final TaskBoardService boardService;
    private final TaskQuestionEntityMapper mapper;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Добавить вопрос к задаче")
    public Mono<TaskQuestionResponseDto> addQuestion(@PathVariable UUID taskId,
                                                     @RequestBody TaskQuestionRequestDto request) {
        return Mono.deferContextual(Mono::just)
                .flatMap(ctx -> boardService.addQuestion(taskId, mapper.requestDtoToEntity(request)))
                .map(mapper::entityToResponseDto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Удалить вопрос вместе с ответом")
    public Mono<Void> deleteQuestion(@PathVariable UUID taskId, @PathVariable UUID id) {
        return boardService.deleteQuestion(taskId, id);
    }

    @PutMapping("/{id}/answer")
    @Operation(summary = "Оставить или изменить ответ на вопрос")
    public Mono<TaskQuestionResponseDto> setAnswer(@PathVariable UUID taskId, @PathVariable UUID id,
                                                   @RequestBody TaskAnswerRequestDto request) {
        return boardService.setAnswer(taskId, id, request.getAnswer()).map(mapper::entityToResponseDto);
    }

    @DeleteMapping("/{id}/answer")
    @Operation(summary = "Удалить ответ; вопрос остаётся")
    public Mono<TaskQuestionResponseDto> deleteAnswer(@PathVariable UUID taskId, @PathVariable UUID id) {
        return boardService.deleteAnswer(taskId, id).map(mapper::entityToResponseDto);
    }
}
