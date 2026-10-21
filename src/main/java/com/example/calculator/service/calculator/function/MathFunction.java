package com.example.calculator.service.calculator.function;

import com.example.calculator.dao.model.type.AngleUnit;

/**
 * Функция калькулятора.
 */
@FunctionalInterface
public interface MathFunction {

    double apply(double[] args, AngleUnit unit);
}
