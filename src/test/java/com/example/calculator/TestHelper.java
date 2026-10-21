package com.example.calculator;

import java.util.Map;

import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Вспомогательные методы тестов.
 */
public final class TestHelper {

    public static final String SESSION_COOKIE = "CALC_SESSION";

    private TestHelper() {
    }

    public static Map<String, String> body(String expression, String angleUnit) {
        return angleUnit == null
                ? Map.of("expression", expression)
                : Map.of("expression", expression, "angleUnit", angleUnit);
    }

    /**
     * Вычисляет выражение в сессии; без сессии возвращает ответ с новой cookie.
     */
    public static WebTestClient.ResponseSpec calculate(WebTestClient client, String expression,
                                                       String angleUnit, String sessionId) {
        WebTestClient.RequestBodySpec spec = client.post().uri("/api/v1/calculation");
        if (sessionId != null) {
            spec.cookie(SESSION_COOKIE, sessionId);
        }
        return spec.bodyValue(body(expression, angleUnit)).exchange();
    }
}
