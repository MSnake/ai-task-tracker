package com.example.calculator.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Map;

import com.example.calculator.config.ReactiveContextFilter;
import com.example.calculator.config.properties.AppProperties;
import com.example.calculator.dao.model.entity.CalculationHistoryEntity;
import com.example.calculator.dao.model.type.AngleUnit;
import com.example.calculator.exception.ErrorCode;
import com.example.calculator.exception.ImpossibleOperationException;
import com.example.calculator.exception.handler.GlobalExceptionHandler;
import com.example.calculator.mapper.entity.CalculationHistoryEntityMapperImpl;
import com.example.calculator.service.CalculationService;
import com.example.calculator.utils.validator.ExpressionValidator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.core.publisher.Mono;

@WebFluxTest(CalculationController.class)
@ContextConfiguration(classes = {CalculationController.class, CalculationHistoryEntityMapperImpl.class,
        ExpressionValidator.class, AppProperties.class, GlobalExceptionHandler.class, ReactiveContextFilter.class})
@DisplayName("Класс CalculationController")
class CalculationControllerTest {

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private CalculationService calculationService;

    private WebTestClient.ResponseSpec post(Map<String, String> body) {
        return client.post().uri("/api/v1/calculation").bodyValue(body).exchange();
    }

    @Nested
    @DisplayName("POST /api/v1/calculation")
    class Calculate {

        @Test
        void testOk() {
            when(calculationService.calculate(any())).thenReturn(Mono.just(CalculationHistoryEntity.builder()
                    .expression("2+2").result("4").angleUnit(AngleUnit.DEG).build()));

            post(Map.of("expression", "2+2", "angleUnit", "DEG")).expectStatus().isOk()
                    .expectHeader().exists("Set-Cookie")
                    .expectBody().jsonPath("$.result").isEqualTo("4")
                    .jsonPath("$.expression").isEqualTo("2+2");
        }

        @Test
        @DisplayName("Ошибка вычисления -> 400 с кодом")
        void testCalculationError() {
            when(calculationService.calculate(any())).thenReturn(
                    Mono.error(new ImpossibleOperationException(ErrorCode.DIVISION_BY_ZERO, "Деление на ноль")));

            post(Map.of("expression", "1/0")).expectStatus().isBadRequest()
                    .expectBody().jsonPath("$.error").isEqualTo("DIVISION_BY_ZERO")
                    .jsonPath("$.message").isEqualTo("Деление на ноль");
        }

        @Test
        @DisplayName("Пустое выражение -> 400 INVALID_INPUT")
        void testEmptyExpression() {
            post(Map.of("expression", " ")).expectStatus().isBadRequest()
                    .expectBody().jsonPath("$.error").isEqualTo("INVALID_INPUT");
        }

        @Test
        @DisplayName("Непредвиденная ошибка -> 500 без деталей")
        void testUnexpected() {
            when(calculationService.calculate(any())).thenReturn(Mono.error(new IllegalStateException("секрет")));

            post(Map.of("expression", "1")).expectStatus().is5xxServerError()
                    .expectBody().jsonPath("$.error").isEqualTo("INTERNAL_ERROR")
                    .jsonPath("$.message").isEqualTo("Внутренняя ошибка сервера");
        }
    }
}
