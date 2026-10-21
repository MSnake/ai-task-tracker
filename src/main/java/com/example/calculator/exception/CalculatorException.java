package com.example.calculator.exception;

import lombok.Getter;

/**
 * Базовое исключение приложения.
 * {@code message} — для логов (английский), {@code userMessage} — для пользователя (русский).
 */
@Getter
public class CalculatorException extends RuntimeException {

    private final ErrorCode code;
    private final String userMessage;

    public CalculatorException(ErrorCode code, String message, String userMessage) {
        super(message);
        this.code = code;
        this.userMessage = userMessage;
    }

    public CalculatorException(ErrorCode code, String userMessage) {
        this(code, "Calculation error: " + code, userMessage);
    }
}
