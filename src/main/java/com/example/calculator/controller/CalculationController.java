package com.example.calculator.controller;

import com.example.calculator.mapper.entity.CalculationHistoryEntityMapper;
import com.example.calculator.model.request.CalculationRequestDto;
import com.example.calculator.model.response.CalculationResponseDto;
import com.example.calculator.service.CalculationService;
import com.example.calculator.utils.validator.ExpressionValidator;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

/**
 * Вычисление выражений.
 */
@RestController
@RequestMapping("/api/v1/calculation")
@RequiredArgsConstructor
@Tag(name = "Вычисления")
public class CalculationController {

    private final CalculationService calculationService;
    private final CalculationHistoryEntityMapper mapper;
    private final ExpressionValidator validator;

    @PostMapping
    @Operation(summary = "Вычислить выражение")
    public Mono<CalculationResponseDto> calculate(@RequestBody CalculationRequestDto request) {
        return Mono.deferContextual(Mono::just)
                .flatMap(ctx -> {
                    validator.validate(request);
                    return calculationService.calculate(mapper.requestDtoToEntity(request));
                })
                .map(mapper::entityToResponseDto);
    }
}
