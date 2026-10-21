package com.example.calculator.service;

import java.util.Objects;
import java.util.UUID;

import com.example.calculator.dao.model.entity.CalculationHistoryEntity;
import com.example.calculator.dao.model.type.AngleUnit;
import com.example.calculator.service.calculator.evaluator.ExpressionEvaluator;
import com.example.calculator.service.entity.CalculationHistoryEntityService;
import com.example.calculator.utils.ContextUtil;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.util.context.ContextView;

/**
 * Вычисление выражений и фоновая запись истории.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CalculationService {

    private final CalculationHistoryEntityService historyService;

    /**
     * Вычисляет выражение. Успешный результат записывается в историю отдельной подпиской
     * после формирования ответа; ошибка записи только логируется.
     *
     * @param input сущность с выражением и единицей угла
     * @return сущность с заполненным результатом
     */
    public Mono<CalculationHistoryEntity> calculate(CalculationHistoryEntity input) {
        return Mono.deferContextual(ctx -> {
            AngleUnit unit = Objects.isNull(input.getAngleUnit()) ? AngleUnit.DEG : input.getAngleUnit();
            String result = ExpressionEvaluator.evaluate(input.getExpression(), unit);
            UUID sessionId = ContextUtil.getSessionId(ctx);
            CalculationHistoryEntity response = CalculationHistoryEntity.builder()
                    .sessionId(sessionId)
                    .expression(input.getExpression())
                    .angleUnit(unit)
                    .result(result)
                    .build();
            saveInBackground(response, ctx);
            return Mono.just(response);
        });
    }

    private void saveInBackground(CalculationHistoryEntity response, ContextView ctx) {
        CalculationHistoryEntity record = CalculationHistoryEntity.builder()
                .sessionId(response.getSessionId())
                .expression(response.getExpression())
                .angleUnit(response.getAngleUnit())
                .result(response.getResult())
                .build();
        historyService.saveAndTrim(record)
                .contextWrite(c -> c.putAll(ctx))
                .subscribeOn(Schedulers.parallel())
                .subscribe(
                        saved -> log.debug("Запись истории сохранена, sessionId={}", saved.getSessionId()),
                        e -> log.error("Не удалось сохранить историю, sessionId={}", record.getSessionId(), e));
    }
}
