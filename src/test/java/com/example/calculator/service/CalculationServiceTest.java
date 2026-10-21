package com.example.calculator.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import com.example.calculator.dao.model.entity.CalculationHistoryEntity;
import com.example.calculator.dao.model.type.AngleUnit;
import com.example.calculator.exception.CalculatorException;
import com.example.calculator.exception.ErrorCode;
import com.example.calculator.service.entity.CalculationHistoryEntityService;
import com.example.calculator.utils.ContextUtil;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@SpringJUnitConfig(classes = CalculationService.class)
@DisplayName("Класс CalculationService")
class CalculationServiceTest {

    private static final UUID SESSION = UUID.randomUUID();

    @MockitoBean
    private CalculationHistoryEntityService historyService;

    private CalculationHistoryEntity input(String expression, AngleUnit unit) {
        return CalculationHistoryEntity.builder().expression(expression).angleUnit(unit).build();
    }

    private Mono<CalculationHistoryEntity> calculate(CalculationService s, String expression, AngleUnit unit) {
        return s.calculate(input(expression, unit))
                .contextWrite(ctx -> ctx.put(ContextUtil.SESSION_ID_KEY, SESSION));
    }

    @Nested
    @DisplayName("Успешное вычисление")
    class Success {

        @Test
        void testOk() {
            CalculationService s = new CalculationService(historyService);
            when(historyService.saveAndTrim(any())).thenReturn(Mono.empty());

            StepVerifier.create(calculate(s, "sin(30)+2^3", AngleUnit.DEG))
                    .expectNextMatches(e -> e.getResult().equals("8.5") && e.getSessionId().equals(SESSION))
                    .verifyComplete();

            ArgumentCaptor<CalculationHistoryEntity> captor = ArgumentCaptor.forClass(CalculationHistoryEntity.class);
            verify(historyService, timeout(2000)).saveAndTrim(captor.capture());
            org.junit.jupiter.api.Assertions.assertEquals("8.5", captor.getValue().getResult());
        }

        @Test
        @DisplayName("Ошибка записи истории не влияет на ответ")
        void testHistoryFailureIgnored() {
            CalculationService s = new CalculationService(historyService);
            when(historyService.saveAndTrim(any())).thenReturn(Mono.error(new IllegalStateException("db down")));

            StepVerifier.create(calculate(s, "2+2", null))
                    .expectNextMatches(e -> e.getResult().equals("4") && e.getAngleUnit() == AngleUnit.DEG)
                    .verifyComplete();
        }
    }

    @Nested
    @DisplayName("Ошибочное вычисление")
    class Failure {

        @Test
        void testNoHistoryOnError() {
            CalculationService s = new CalculationService(historyService);

            StepVerifier.create(calculate(s, "1/0", AngleUnit.DEG))
                    .expectErrorMatches(e -> e instanceof CalculatorException c
                            && c.getCode() == ErrorCode.DIVISION_BY_ZERO)
                    .verify();

            verify(historyService, never()).saveAndTrim(any());
        }
    }
}
