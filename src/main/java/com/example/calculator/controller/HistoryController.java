package com.example.calculator.controller;

import com.example.calculator.mapper.entity.CalculationHistoryEntityMapper;
import com.example.calculator.model.response.HistoryItemResponseDto;
import com.example.calculator.service.entity.CalculationHistoryEntityService;
import com.example.calculator.utils.ContextUtil;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * История вычислений текущей сессии.
 */
@RestController
@RequestMapping("/api/v1/history")
@RequiredArgsConstructor
@Tag(name = "История")
public class HistoryController {

    private final CalculationHistoryEntityService historyService;
    private final CalculationHistoryEntityMapper mapper;

    @GetMapping
    @Operation(summary = "Последние вычисления текущей сессии, от новых к старым")
    public Flux<HistoryItemResponseDto> getHistory(@RequestParam(defaultValue = "50") int limit) {
        return Mono.deferContextual(Mono::just)
                .flatMapMany(ctx -> historyService.findLastBySessionId(ContextUtil.getSessionId(ctx), limit))
                .map(mapper::entityToHistoryItemDto);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Очистить историю текущей сессии")
    public Mono<Void> clearHistory() {
        return Mono.deferContextual(Mono::just)
                .flatMap(ctx -> historyService.deleteBySessionId(ContextUtil.getSessionId(ctx)));
    }
}
