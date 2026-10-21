package com.example.calculator.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;

import com.example.calculator.config.ReactiveContextFilter;
import com.example.calculator.dao.model.entity.CalculationHistoryEntity;
import com.example.calculator.dao.model.type.AngleUnit;
import com.example.calculator.exception.handler.GlobalExceptionHandler;
import com.example.calculator.mapper.entity.CalculationHistoryEntityMapperImpl;
import com.example.calculator.service.entity.CalculationHistoryEntityService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@WebFluxTest(HistoryController.class)
@ContextConfiguration(classes = {HistoryController.class, CalculationHistoryEntityMapperImpl.class,
        GlobalExceptionHandler.class, ReactiveContextFilter.class})
@DisplayName("Класс HistoryController")
class HistoryControllerTest {

    private static final String SESSION = UUID.randomUUID().toString();

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private CalculationHistoryEntityService historyService;

    @Nested
    @DisplayName("GET /api/v1/history")
    class Get {

        @Test
        void testOk() {
            CalculationHistoryEntity entity = CalculationHistoryEntity.builder()
                    .expression("2+2").result("4").angleUnit(AngleUnit.DEG).build();
            entity.setCreateTime(Instant.parse("2026-01-01T00:00:00Z"));
            when(historyService.findLastBySessionId(eq(UUID.fromString(SESSION)), eq(10)))
                    .thenReturn(Flux.just(entity));

            client.get().uri("/api/v1/history?limit=10").cookie("CALC_SESSION", SESSION).exchange()
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$[0].expression").isEqualTo("2+2")
                    .jsonPath("$[0].result").isEqualTo("4")
                    .jsonPath("$[0].createdAt").isEqualTo("2026-01-01T00:00:00Z");
        }

        @Test
        @DisplayName("Нечисловой limit -> 400")
        void testBadLimit() {
            client.get().uri("/api/v1/history?limit=abc").exchange().expectStatus().isBadRequest();
        }
    }

    @Nested
    @DisplayName("DELETE /api/v1/history")
    class Delete {

        @Test
        void testOk() {
            when(historyService.deleteBySessionId(any())).thenReturn(Mono.empty());

            client.delete().uri("/api/v1/history").cookie("CALC_SESSION", SESSION).exchange()
                    .expectStatus().isNoContent();

            verify(historyService).deleteBySessionId(UUID.fromString(SESSION));
        }
    }
}
