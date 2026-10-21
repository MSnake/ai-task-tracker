package com.example.calculator.service.calculator.function;

import java.util.HashMap;
import java.util.Map;

import com.example.calculator.dao.model.type.AngleUnit;
import com.example.calculator.exception.ErrorCode;
import com.example.calculator.exception.ImpossibleOperationException;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Реестр функций и констант.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FunctionRegistry {

    private record Entry(int arity, MathFunction fn) {
    }

    private static final Map<String, Entry> FUNCTIONS = new HashMap<>();
    private static final Map<String, Double> CONSTANTS = Map.of("pi", Math.PI, "e", Math.E);

    static {
        reg("sin", 1, (a, u) -> trig(a[0], u, 0));
        reg("cos", 1, (a, u) -> trig(a[0], u, 1));
        reg("tan", 1, (a, u) -> trig(a[0], u, 2));
        reg("asin", 1, (a, u) -> {
            requireRange(a[0]);
            return fromRad(Math.asin(a[0]), u);
        });
        reg("acos", 1, (a, u) -> {
            requireRange(a[0]);
            return fromRad(Math.acos(a[0]), u);
        });
        reg("atan", 1, (a, u) -> fromRad(Math.atan(a[0]), u));
        reg("sinh", 1, (a, u) -> Math.sinh(a[0]));
        reg("cosh", 1, (a, u) -> Math.cosh(a[0]));
        reg("tanh", 1, (a, u) -> Math.tanh(a[0]));
        reg("ln", 1, (a, u) -> Math.log(positive(a[0])));
        reg("log", 1, (a, u) -> Math.log10(positive(a[0])));
        reg("log2", 1, (a, u) -> Math.log(positive(a[0])) / Math.log(2));
        reg("exp", 1, (a, u) -> Math.exp(a[0]));
        reg("floor", 1, (a, u) -> Math.floor(a[0]));
        reg("ceil", 1, (a, u) -> Math.ceil(a[0]));
        reg("round", 1, (a, u) -> Math.floor(a[0] + 0.5));
        reg("abs", 1, (a, u) -> Math.abs(a[0]));
        reg("sqrt", 1, (a, u) -> {
            if (a[0] < 0) {
                throw domain("Квадратный корень из отрицательного числа");
            }
            return Math.sqrt(a[0]);
        });
        reg("root", 2, (a, u) -> root(a[0], a[1]));
        reg("mod", 2, (a, u) -> mod(a[0], a[1]));
    }

    private static void reg(String name, int arity, MathFunction fn) {
        FUNCTIONS.put(name, new Entry(arity, fn));
    }

    public static boolean isFunction(String name) {
        return FUNCTIONS.containsKey(name);
    }

    public static int arity(String name) {
        return FUNCTIONS.get(name).arity();
    }

    public static double call(String name, double[] args, AngleUnit unit) {
        return FUNCTIONS.get(name).fn().apply(args, unit);
    }

    public static Double constant(String name) {
        return CONSTANTS.get(name);
    }

    /** Остаток от деления (знак как у делимого). */
    public static double mod(double a, double b) {
        if (b == 0) {
            throw divisionByZero();
        }
        return a % b;
    }

    /** Факториал целого неотрицательного числа. */
    public static double factorial(double x) {
        if (x < 0 || x != Math.floor(x) || x > 170) {
            throw domain("Факториал определён для целых чисел от 0 до 170");
        }
        double r = 1;
        for (int i = 2; i <= (int) x; i++) {
            r *= i;
        }
        return r;
    }

    public static ImpossibleOperationException divisionByZero() {
        return new ImpossibleOperationException(ErrorCode.DIVISION_BY_ZERO, "Деление на ноль");
    }

    private static double root(double x, double n) {
        if (n != Math.floor(n) || n == 0) {
            throw domain("Степень корня должна быть ненулевым целым числом");
        }
        if (x < 0) {
            if (n % 2 == 0) {
                throw domain("Корень чётной степени из отрицательного числа");
            }
            return -Math.pow(-x, 1.0 / n);
        }
        if (n == 3) {
            return Math.cbrt(x);
        }
        if (x == 0 && n < 0) {
            throw divisionByZero();
        }
        return Math.pow(x, 1.0 / n);
    }

    private static double trig(double x, AngleUnit unit, int kind) {
        double r = x;
        if (unit == AngleUnit.DEG) {
            double d = x % 360;
            if (d < 0) {
                d += 360;
            }
            if (d % 90 == 0) {
                int q = (int) (d / 90);
                return switch (kind) {
                    case 0 -> new double[]{0, 1, 0, -1}[q];
                    case 1 -> new double[]{1, 0, -1, 0}[q];
                    default -> {
                        if (q % 2 == 1) {
                            throw domain("Тангенс не определён для " + x + "°");
                        }
                        yield 0;
                    }
                };
            }
            r = Math.toRadians(d);
        }
        double v = switch (kind) {
            case 0 -> Math.sin(r);
            case 1 -> Math.cos(r);
            default -> Math.tan(r);
        };
        return Math.abs(v) < 1e-15 ? 0 : v;
    }

    private static double fromRad(double r, AngleUnit unit) {
        return unit == AngleUnit.DEG ? Math.toDegrees(r) : r;
    }

    private static void requireRange(double x) {
        if (x < -1 || x > 1) {
            throw domain("Аргумент должен лежать в диапазоне [-1; 1]");
        }
    }

    private static double positive(double x) {
        if (x <= 0) {
            throw domain("Аргумент логарифма должен быть положительным");
        }
        return x;
    }

    private static ImpossibleOperationException domain(String message) {
        return new ImpossibleOperationException(ErrorCode.DOMAIN_ERROR, message);
    }
}
