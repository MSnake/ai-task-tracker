package com.tgu.tasktracker.exception.handler;

import com.tgu.tasktracker.exception.BadRequestException;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.exception.TrackerException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.model.exception.ErrorResponseDto;

import org.springframework.core.codec.DecodingException;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebInputException;

import lombok.extern.slf4j.Slf4j;

/**
 * Единственное место преобразования исключений в HTTP-ответы.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ErrorResponseDto> handleNotFound(NotFoundException e) {
        log.warn("Объект не найден: {}", e.getMessage());
        return build(HttpStatus.NOT_FOUND, "NOT_FOUND", e);
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ErrorResponseDto> handleBadRequest(BadRequestException e) {
        log.warn("Некорректный запрос: {}", e.getMessage());
        return build(HttpStatus.BAD_REQUEST, "BAD_REQUEST", e);
    }

    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ErrorResponseDto> handleValidation(ValidationException e) {
        log.warn("Ошибка валидации: {}", e.getMessage());
        return build(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", e);
    }

    @ExceptionHandler(ImpossibleOperationException.class)
    public ResponseEntity<ErrorResponseDto> handleImpossible(ImpossibleOperationException e) {
        log.warn("Операция невозможна: {}", e.getMessage());
        return build(HttpStatus.CONFLICT, "IMPOSSIBLE_OPERATION", e);
    }

    @ExceptionHandler(TrackerException.class)
    public ResponseEntity<ErrorResponseDto> handleTracker(TrackerException e) {
        log.error("Ошибка приложения", e);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", e);
    }

    @ExceptionHandler({ServerWebInputException.class, DecodingException.class})
    public ResponseEntity<ErrorResponseDto> handleInput(Exception e) {
        log.debug("Некорректный запрос: {}", e.getMessage());
        return ResponseEntity.badRequest().body(new ErrorResponseDto("BAD_REQUEST", "Некорректный запрос"));
    }

    @ExceptionHandler(DataBufferLimitException.class)
    public ResponseEntity<ErrorResponseDto> handleTooLarge(DataBufferLimitException e) {
        log.debug("Превышен размер запроса: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(new ErrorResponseDto("PAYLOAD_TOO_LARGE", "Размер данных превышает допустимый"));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponseDto> handleStatus(ResponseStatusException e) {
        HttpStatus status = HttpStatus.resolve(e.getStatusCode().value());
        String name = status != null ? status.name() : "ERROR";
        log.debug("HTTP {}: {}", e.getStatusCode(), e.getMessage());
        return ResponseEntity.status(e.getStatusCode()).body(new ErrorResponseDto(name, e.getReason()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponseDto> handleUnexpected(Exception e) {
        log.error("Непредвиденная ошибка", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponseDto("INTERNAL_ERROR", "Внутренняя ошибка сервера"));
    }

    private ResponseEntity<ErrorResponseDto> build(HttpStatus status, String code, TrackerException e) {
        return ResponseEntity.status(status).body(new ErrorResponseDto(code, e.getUserMessage()));
    }
}
