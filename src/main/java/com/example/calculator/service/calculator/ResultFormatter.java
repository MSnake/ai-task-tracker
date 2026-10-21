package com.example.calculator.service.calculator;

import java.math.BigDecimal;
import java.math.MathContext;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Форматирует результат: 12 значащих цифр, без хвостовых нулей.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ResultFormatter {

    private static final MathContext MC = new MathContext(12);

    public static String format(double value) {
        if (value == 0) {
            return "0";
        }
        BigDecimal bd = BigDecimal.valueOf(value).round(MC).stripTrailingZeros();
        double abs = Math.abs(value);
        if (abs >= 1e15 || abs < 1e-9) {
            return bd.toString();
        }
        return bd.toPlainString();
    }
}
