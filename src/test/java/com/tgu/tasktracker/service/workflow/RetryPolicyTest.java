package com.tgu.tasktracker.service.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Класс RetryPolicy")
class RetryPolicyTest {

    private final RetryPolicy policy = new RetryPolicy(3, Duration.ofMinutes(1), Duration.ofMinutes(10));

    @Nested
    @DisplayName("Пауза перед повтором")
    class DelayAfter {

        @Test
        @DisplayName("Растёт вдвое после каждой попытки")
        void testOkExponential() {
            assertEquals(Duration.ofMinutes(1), policy.delayAfter(1));
            assertEquals(Duration.ofMinutes(2), policy.delayAfter(2));
            assertEquals(Duration.ofMinutes(4), policy.delayAfter(3));
        }

        @Test
        @DisplayName("Не превышает потолок, в том числе при огромном номере попытки")
        void testCapped() {
            assertEquals(Duration.ofMinutes(10), policy.delayAfter(5));
            assertEquals(Duration.ofMinutes(10), policy.delayAfter(100));
            assertEquals(Duration.ofMinutes(10), policy.delayAfter(Integer.MAX_VALUE));
        }
    }
}
