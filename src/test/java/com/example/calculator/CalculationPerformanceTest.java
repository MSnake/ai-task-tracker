package com.example.calculator;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Нагрузочный тест: 50 RPS, p95 времени ответа POST /api/v1/calculation не более 30 мс
 * (после прогрева в 200 запросов). Замер ведётся на loopback, без внешней сети.
 */
@Tag("performance")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("Класс CalculationController (нагрузка)")
class CalculationPerformanceTest {

    private static final int WARMUP = 200;
    private static final int RPS = 50;
    private static final int SECONDS = 10;
    private static final long P95_LIMIT_MS = 30;

    @Value("${local.server.port}")
    private int port;

    private Mono<Long> request(WebClient client, String sessionId) {
        long start = System.nanoTime();
        return client.post().uri("/api/v1/calculation")
                .cookie("CALC_SESSION", sessionId)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("expression", "sin(30)+2^3*sqrt(16)", "angleUnit", "DEG"))
                .retrieve().toBodilessEntity()
                .map(r -> (System.nanoTime() - start) / 1_000_000);
    }

    @Test
    @DisplayName("p95 <= 30 мс при 50 RPS")
    void testP95() {
        WebClient client = WebClient.create("http://localhost:" + port);
        String session = UUID.randomUUID().toString();

        Flux.range(0, WARMUP).concatMap(i -> request(client, session)).blockLast();

        long[] latencies = Flux.interval(Duration.ofMillis(1000 / RPS))
                .take((long) RPS * SECONDS)
                .flatMap(i -> request(client, session), 200)
                .collectList().block(Duration.ofSeconds(60))
                .stream().mapToLong(Long::longValue).sorted().toArray();

        long p95 = latencies[(int) Math.ceil(latencies.length * 0.95) - 1];
        System.out.printf("Запросов: %d, p50=%d мс, p95=%d мс, max=%d мс%n", latencies.length,
                latencies[latencies.length / 2], p95, Arrays.stream(latencies).max().orElse(0));
        assertThat(latencies).hasSize(RPS * SECONDS);
        assertThat(p95).isLessThanOrEqualTo(P95_LIMIT_MS);
    }
}
