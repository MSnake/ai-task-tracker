package com.tgu.tasktracker.controller;

import java.util.UUID;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.type.TaskIconType;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.mapper.entity.TaskEntityMapper;
import com.tgu.tasktracker.model.request.TaskIconRequestDto;
import com.tgu.tasktracker.model.response.TaskResponseDto;
import com.tgu.tasktracker.service.TaskBoardService;
import com.tgu.tasktracker.utils.FilePartUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/**
 * Иконка задачи: эмодзи или загруженная картинка.
 */
@RestController
@RequestMapping("/api/v1/task/{id}/icon")
@RequiredArgsConstructor
@Tag(name = "Иконка задачи")
public class TaskIconController {

    private final TaskBoardService boardService;
    private final TaskEntityMapper mapper;
    private final AppProperties properties;

    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Загрузить картинку-иконку (png/jpg/webp/svg, до 1 МБ), поле формы file")
    public Mono<TaskResponseDto> uploadImage(@PathVariable UUID id, @RequestPart("file") Mono<FilePart> file) {
        return file.switchIfEmpty(Mono.error(new ValidationException("File part is missing", "Файл не передан")))
                .flatMap(part -> FilePartUtils.readBytes(part, properties.getIcon().getMaxSizeBytes())
                        .flatMap(bytes -> boardService.setImageIcon(id, FilePartUtils.contentType(part), bytes)))
                .map(mapper::entityToResponseDto);
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Установить эмодзи в качестве иконки")
    public Mono<TaskResponseDto> setEmoji(@PathVariable UUID id, @RequestBody TaskIconRequestDto request) {
        return boardService.setEmojiIcon(id, request.getEmoji()).map(mapper::entityToResponseDto);
    }

    @GetMapping
    @Operation(summary = "Получить загруженную картинку-иконку")
    public Mono<ResponseEntity<byte[]>> getImage(@PathVariable UUID id) {
        return boardService.getIcon(id)
                .filter(task -> task.getIconType() == TaskIconType.IMAGE)
                .switchIfEmpty(Mono.error(new NotFoundException("Task has no uploaded icon: " + id,
                        "У задачи нет загруженной иконки")))
                .map(task -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(task.getIconContentType()))
                        .cacheControl(CacheControl.noCache())
                        .header("X-Content-Type-Options", "nosniff")
                        .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; sandbox")
                        .body(task.getIconData()));
    }

    @DeleteMapping
    @Operation(summary = "Сбросить иконку к значению по умолчанию")
    public Mono<TaskResponseDto> reset(@PathVariable UUID id) {
        return boardService.resetIcon(id).map(mapper::entityToResponseDto);
    }
}
