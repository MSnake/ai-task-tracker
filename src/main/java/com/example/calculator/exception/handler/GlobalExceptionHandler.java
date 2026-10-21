package com.example.calculator.exception.handler;

import com.example.calculator.exception.CalculatorException;
import com.example.calculator.model.exception.ErrorResponseDto;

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

    @ExceptionHandler(CalculatorException.class)
    public ResponseEntity<ErrorResponseDto> handleCalculator(CalculatorException e) {
        log.warn("Ошибка вычисления [{}]: {}", e.getCode(), e.getUserMessage());
        return ResponseEntity.badRequest().body(new ErrorResponseDto(e.getCode().name(), e.getUserMessage()));
    }

    @ExceptionHandler(ServerWebInputException.class)
    public ResponseEntity<ErrorResponseDto> handleInput(ServerWebInputException e) {
        log.debug("Некорректный запрос: {}", e.getMessage());
        return ResponseEntity.badRequest()
                .body(new ErrorResponseDto("INVALID_INPUT", "Некорректный запрос"));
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
}
