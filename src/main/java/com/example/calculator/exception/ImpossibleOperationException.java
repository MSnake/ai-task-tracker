package com.example.calculator.exception;

/**
 * Математически невозможная операция.
 */
public class ImpossibleOperationException extends CalculatorException {

    public ImpossibleOperationException(ErrorCode code, String userMessage) {
        super(code, userMessage);
    }

    public ImpossibleOperationException(ErrorCode code, String message, String userMessage) {
        super(code, message, userMessage);
    }
}
