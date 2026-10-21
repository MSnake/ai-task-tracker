package com.example.calculator.utils.validator;

import java.util.Objects;

import com.example.calculator.config.properties.AppProperties;
import com.example.calculator.exception.ErrorCode;
import com.example.calculator.exception.ValidationException;
import com.example.calculator.model.request.CalculationRequestDto;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;

/**
 * Проверяет выражение: непустое, длина и глубина вложенности скобок в пределах лимитов.
 */
@Component
@RequiredArgsConstructor
public class ExpressionValidator implements DefaultPayloadValidator<CalculationRequestDto> {

    private final AppProperties properties;

    @Override
    public void validate(CalculationRequestDto payload) {
        if (Objects.isNull(payload) || !StringUtils.hasText(payload.getExpression())) {
            throw new ValidationException(ErrorCode.INVALID_INPUT, "Выражение не должно быть пустым");
        }
        String expression = payload.getExpression();
        int maxLength = properties.getCalculator().getMaxExpressionLength();
        if (expression.length() > maxLength) {
            throw new ValidationException(ErrorCode.INVALID_INPUT,
                    "Длина выражения не должна превышать " + maxLength + " символов");
        }
        int maxDepth = properties.getCalculator().getMaxDepth();
        int depth = 0;
        for (int i = 0; i < expression.length(); i++) {
            char c = expression.charAt(i);
            if (c == '(') {
                depth++;
                if (depth > maxDepth) {
                    throw new ValidationException(ErrorCode.INVALID_INPUT,
                            "Глубина вложенности не должна превышать " + maxDepth);
                }
            } else if (c == ')' && depth > 0) {
                depth--;
            }
        }
    }
}
