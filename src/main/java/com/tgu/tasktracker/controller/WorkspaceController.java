package com.tgu.tasktracker.controller;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.WorkspaceEntity;
import com.tgu.tasktracker.mapper.entity.WorkspaceEntityMapper;
import com.tgu.tasktracker.model.request.WorkspaceRequestDto;
import com.tgu.tasktracker.model.response.WorkspaceResponseDto;
import com.tgu.tasktracker.service.entity.WorkspaceEntityService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * REST-API рабочих областей.
 */
@RestController
@RequestMapping("/api/v1/workspace")
@RequiredArgsConstructor
@Tag(name = "Рабочие области")
public class WorkspaceController {

    private final WorkspaceEntityService service;
    private final WorkspaceEntityMapper mapper;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Создать рабочую область (код задаётся один раз)")
    public Mono<WorkspaceResponseDto> create(@RequestBody WorkspaceRequestDto request) {
        return Mono.deferContextual(Mono::just)
                .flatMap(ctx -> service.createWorkspace(mapper.requestDtoToEntity(request)))
                .map(mapper::entityToResponseDto);
    }

    @GetMapping
    @Operation(summary = "Список рабочих областей с числом задач")
    public Flux<WorkspaceResponseDto> findAll() {
        return service.findAllWithTaskCount().map(mapper::entityToResponseDto);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Рабочая область по идентификатору")
    public Mono<WorkspaceResponseDto> findById(@PathVariable UUID id) {
        return service.getById(id).map(mapper::entityToResponseDto);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Изменить рабочую область (код не меняется, поле code игнорируется)")
    public Mono<WorkspaceResponseDto> update(@PathVariable UUID id, @RequestBody WorkspaceRequestDto request) {
        return Mono.deferContextual(Mono::just).flatMap(ctx -> {
            WorkspaceEntity source = mapper.requestDtoToEntity(request);
            source.setCode(null);
            return service.updateWorkspace(id, source);
        }).map(mapper::entityToResponseDto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Удалить рабочую область (только без задач и не область по умолчанию)")
    public Mono<Void> delete(@PathVariable UUID id) {
        return Mono.deferContextual(Mono::just).flatMap(ctx -> service.deleteWorkspace(id));
    }
}
