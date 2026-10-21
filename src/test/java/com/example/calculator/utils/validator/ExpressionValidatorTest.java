package com.example.calculator.utils.validator;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.calculator.config.properties.AppProperties;
import com.example.calculator.exception.ErrorCode;
import com.example.calculator.exception.ValidationException;
import com.example.calculator.model.request.CalculationRequestDto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Класс ExpressionValidator")
class ExpressionValidatorTest {

    private final ExpressionValidator validator = new ExpressionValidator(new AppProperties());

    private CalculationRequestDto request(String expression) {
        CalculationRequestDto dto = new CalculationRequestDto();
        dto.setExpression(expression);
        return dto;
    }

    @Nested
    @DisplayName("Корректные выражения")
    class Valid {

        @Test
        void testOk() {
            assertDoesNotThrow(() -> validator.validate(request("2+2")));
        }

        @Test
        @DisplayName("Ровно 500 символов и ровно 100 уровней скобок допустимы")
        void testBoundaries() {
            assertDoesNotThrow(() -> validator.validate(request("1".repeat(500))));
            assertDoesNotThrow(() -> validator.validate(request("(".repeat(100) + "1" + ")".repeat(100))));
        }
    }

    @Nested
    @DisplayName("Некорректные выражения")
    class Invalid {

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = "   ")
        void testEmpty(String expression) {
            assertEquals(ErrorCode.INVALID_INPUT,
                    assertThrows(ValidationException.class, () -> validator.validate(request(expression))).getCode());
        }

        @Test
        void testTooLong() {
            assertEquals(ErrorCode.INVALID_INPUT, assertThrows(ValidationException.class,
                    () -> validator.validate(request("1".repeat(501)))).getCode());
        }

        @Test
        void testTooDeep() {
            String deep = "(".repeat(101) + "1" + ")".repeat(101);
            assertEquals(ErrorCode.INVALID_INPUT, assertThrows(ValidationException.class,
                    () -> validator.validate(request(deep))).getCode());
        }
    }
}
