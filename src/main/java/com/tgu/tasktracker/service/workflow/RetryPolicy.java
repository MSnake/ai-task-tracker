package com.tgu.tasktracker.service.workflow;

import java.time.Duration;

/**
 * Политика повтора сбойных запусков агента.
 *
 * @param maxAttempts максимум попыток подряд, включая первую; {@code 1} — повтор выключен
 * @param backoff     пауза после первой попытки; далее удваивается
 * @param maxBackoff  потолок паузы
 */
public record RetryPolicy(int maxAttempts, Duration backoff, Duration maxBackoff) {

    /** Номер попытки, после которого удвоение паузы заведомо превышает любой потолок. */
    private static final int MAX_SHIFT = 30;

    /**
     * Пауза после неудачной попытки с номером {@code attempt}: {@code min(backoff * 2^(attempt-1), maxBackoff)}.
     */
    public Duration delayAfter(int attempt) {
        int shift = Math.min(Math.max(attempt - 1, 0), MAX_SHIFT);
        Duration delay;
        try {
            delay = backoff.multipliedBy(1L << shift);
        } catch (ArithmeticException e) {
            return maxBackoff;
        }
        return delay.compareTo(maxBackoff) > 0 ? maxBackoff : delay;
    }
}
