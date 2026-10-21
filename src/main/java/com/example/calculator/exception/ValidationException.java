package com.example.calculator.exception;

/**
 * Ошибка валидации или синтаксиса выражения.
 */
public class ValidationException extends CalculatorException {

    public ValidationException(ErrorCode code, String userMessage) {
        super(code, userMessage);
    }

    public ValidationException(ErrorCode code, String message, String userMessage) {
        super(code, message, userMessage);
    }
}
