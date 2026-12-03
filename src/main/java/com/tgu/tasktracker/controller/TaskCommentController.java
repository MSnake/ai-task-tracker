package com.tgu.tasktracker.controller;

import java.util.UUID;

import com.tgu.tasktracker.mapper.entity.TaskCommentEntityMapper;
import com.tgu.tasktracker.model.request.TaskCommentRequestDto;
import com.tgu.tasktracker.model.response.TaskCommentResponseDto;
import com.tgu.tasktracker.service.TaskBoardService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Комментарии к задаче.
 */
@RestController
@RequestMapping("/api/v1/task/{taskId}/comment")
@RequiredArgsConstructor
@Tag(name = "Комментарии к задаче")
public class TaskCommentController {

    private final TaskBoardService boardService;
    private final TaskCommentEntityMapper mapper;

    @GetMapping
    @Operation(summary = "Комментарии задачи от старых к новым")
    public Flux<TaskCommentResponseDto> list(@PathVariable UUID taskId) {
        return boardService.listComments(taskId).map(mapper::entityToResponseDto);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Добавить комментарий человека к задаче")
    public Mono<TaskCommentResponseDto> add(@PathVariable UUID taskId, @RequestBody TaskCommentRequestDto request) {
        return Mono.deferContextual(Mono::just)
                .flatMap(ctx -> boardService.addComment(taskId, request.getText()))
                .map(mapper::entityToResponseDto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Удалить обычный комментарий; вердикт AI-Reviewer удалить нельзя")
    public Mono<Void> delete(@PathVariable UUID taskId, @PathVariable UUID id) {
        return boardService.deleteComment(taskId, id);
    }
}
