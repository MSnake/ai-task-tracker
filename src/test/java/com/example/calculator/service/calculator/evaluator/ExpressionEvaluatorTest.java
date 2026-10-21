package com.example.calculator.service.calculator.evaluator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.calculator.dao.model.type.AngleUnit;
import com.example.calculator.exception.CalculatorException;
import com.example.calculator.exception.ErrorCode;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Класс ExpressionEvaluator")
class ExpressionEvaluatorTest {

    private static String deg(String expression) {
        return ExpressionEvaluator.evaluate(expression, AngleUnit.DEG);
    }

    private static ErrorCode errorOf(String expression) {
        return assertThrows(CalculatorException.class, () -> deg(expression)).getCode();
    }

    @Nested
    @DisplayName("Арифметика и приоритеты")
    class Arithmetic {

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
                "2+3*4,14", "(2+3)*4,20", "10/4,2.5", "7-10,-3", "-2^2,-4", "2^3^2,512", "2^-1,0.5",
                "--3,3", "200*10%,20", "50%,0.5", "5!,120", "0!,1", "10 mod 3,1",
                "'sqrt(16)+root(27,3)',7", "'root(16,4)',2", "abs(-5),5", "0.1+0.2,0.3", "2×3÷6,1",
                "1−1,0", "3!^2,36"
        })
        void testOk(String expression, String expected) {
            assertEquals(expected, deg(expression));
        }

        @Test
        @DisplayName("mod как функция")
        void testModFunction() {
            assertEquals("1", deg("mod(10,3)"));
        }
    }

    @Nested
    @DisplayName("Функции и константы")
    class Functions {

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource({
                "sin(30),0.5", "sin(180),0", "cos(90),0", "cos(60),0.5", "tan(45),1", "asin(0.5),30",
                "acos(0.5),60", "atan(1),45", "ln(e),1", "log(1000),3", "log2(8),3", "exp(0),1",
                "floor(2.7),2", "ceil(2.1),3", "round(2.5),3", "sinh(0),0", "cosh(0),1", "tanh(0),0",
                "pi,3.14159265359", "SIN(30),0.5"
        })
        void testDeg(String expression, String expected) {
            assertEquals(expected, deg(expression));
        }

        @Test
        @DisplayName("RAD: sin(pi/2) = 1")
        void testRad() {
            assertEquals("1", ExpressionEvaluator.evaluate("sin(pi/2)", AngleUnit.RAD));
        }

        @Test
        @DisplayName("Единица угла по умолчанию — DEG")
        void testDefaultUnit() {
            assertEquals("0", ExpressionEvaluator.evaluate("sin(180)", null));
        }
    }

    @Nested
    @DisplayName("Ошибки")
    class Errors {

        @ParameterizedTest
        @ValueSource(strings = {"1/0", "5 mod 0", "0^-1"})
        void testDivisionByZero(String expression) {
            assertEquals(ErrorCode.DIVISION_BY_ZERO, errorOf(expression));
        }

        @ParameterizedTest
        @ValueSource(strings = {"sqrt(-1)", "ln(0)", "asin(2)", "(-1)!", "2.5!", "tan(90)", "root(-4,2)"})
        void testDomain(String expression) {
            assertEquals(ErrorCode.DOMAIN_ERROR, errorOf(expression));
        }

        @ParameterizedTest
        @ValueSource(strings = {"2+*3", "(1+2", "1+2)", "foo(1)", "sin", "2 3", "1..2", "2 $ 3", "root(1)"})
        void testSyntax(String expression) {
            assertEquals(ErrorCode.SYNTAX_ERROR, errorOf(expression));
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "   "})
        void testEmpty(String expression) {
            assertEquals(ErrorCode.INVALID_INPUT, errorOf(expression));
        }
    }
}
