package com.tgu.tasktracker.controller;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.mapper.entity.TaskArtifactEntityMapper;
import com.tgu.tasktracker.model.request.TaskLinkRequestDto;
import com.tgu.tasktracker.model.response.TaskArtifactResponseDto;
import com.tgu.tasktracker.service.TaskBoardService;
import com.tgu.tasktracker.utils.FilePartUtils;
import com.tgu.tasktracker.utils.validator.ArtifactValidator;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/**
 * Артефакты выполнения задачи: файлы и ссылки.
 */
@RestController
@RequestMapping("/api/v1/task/{taskId}/artifact")
@RequiredArgsConstructor
@Tag(name = "Артефакты задачи")
public class TaskArtifactController {

    private final TaskBoardService boardService;
    private final TaskArtifactEntityMapper mapper;
    private final AppProperties properties;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Приложить файл (документ или картинку), поле формы file")
    public Mono<TaskArtifactResponseDto> uploadFile(@PathVariable UUID taskId,
                                                    @RequestPart("file") Mono<FilePart> file) {
        return file.switchIfEmpty(Mono.error(new ValidationException("File part is missing", "Файл не передан")))
                .flatMap(part -> FilePartUtils.readBytes(part, properties.getArtifact().getMaxSizeBytes())
                        .flatMap(bytes -> boardService.addFileArtifact(taskId, part.filename(),
                                FilePartUtils.contentType(part), bytes)))
                .map(mapper::entityToResponseDto);
    }

    @PostMapping(value = "/link", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Добавить ссылку на web-ресурс")
    public Mono<TaskArtifactResponseDto> addLink(@PathVariable UUID taskId, @RequestBody TaskLinkRequestDto request) {
        return boardService.addLinkArtifact(taskId, request.getUrl(), request.getName())
                .map(mapper::entityToResponseDto);
    }

    @GetMapping("/{id}/download")
    @Operation(summary = "Скачать файл-артефакт")
    public Mono<ResponseEntity<byte[]>> download(@PathVariable UUID taskId, @PathVariable UUID id) {
        return boardService.getFileArtifact(taskId, id).map(artifact -> ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(artifact.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(artifact.getName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .body(artifact.getData()));
    }

    @GetMapping("/{id}/view")
    @Operation(summary = "Открыть файл-артефакт в браузере без скачивания (картинки, pdf, txt, md, json)")
    public Mono<ResponseEntity<byte[]>> view(@PathVariable UUID taskId, @PathVariable UUID id) {
        return boardService.getViewableArtifact(taskId, id).map(artifact -> {
            String contentType = ArtifactValidator.viewContentType(artifact.getName());
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                            .filename(artifact.getName(), StandardCharsets.UTF_8).build().toString())
                    .header("X-Content-Type-Options", "nosniff")
                    .header("Content-Security-Policy", contentType.equals("application/pdf")
                            ? "default-src 'none'" : "default-src 'none'; img-src 'self'; sandbox")
                    .body(artifact.getData());
        });
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Удалить артефакт")
    public Mono<Void> delete(@PathVariable UUID taskId, @PathVariable UUID id) {
        return boardService.deleteArtifact(taskId, id);
    }
}
