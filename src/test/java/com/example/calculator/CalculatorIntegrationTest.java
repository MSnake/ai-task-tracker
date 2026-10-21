package com.example.calculator;

import static com.example.calculator.TestHelper.SESSION_COOKIE;
import static com.example.calculator.TestHelper.calculate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
@DisplayName("Класс CalculatorApplication (интеграционный)")
class CalculatorIntegrationTest {

    @Autowired
    private WebTestClient client;

    @Autowired
    private DatabaseClient databaseClient;

    @BeforeEach
    void cleanDb() {
        databaseClient.sql("DELETE FROM calculation_history").fetch().rowsUpdated().block();
    }

    private String newSession() {
        return UUID.randomUUID().toString();
    }

    private List<String> history(String session) {
        return client.get().uri("/api/v1/history").cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isOk()
                .returnResult(java.util.Map.class).getResponseBody()
                .map(m -> (String) m.get("expression")).collectList().block();
    }

    private void awaitHistorySize(String session, int size) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(history(session)).hasSize(size));
    }

    @Nested
    @DisplayName("POST /api/v1/calculation")
    class Calculate {

        @Test
        void testOk() {
            calculate(client, "2+3*4", null, newSession()).expectStatus().isOk()
                    .expectBody().jsonPath("$.result").isEqualTo("14")
                    .jsonPath("$.expression").isEqualTo("2+3*4").jsonPath("$.angleUnit").isEqualTo("DEG");
        }

        @Test
        @DisplayName("DEG/RAD")
        void testAngleUnit() {
            calculate(client, "sin(30)+2^3", "DEG", newSession()).expectBody().jsonPath("$.result").isEqualTo("8.5");
            calculate(client, "sin(pi/2)", "RAD", newSession()).expectBody().jsonPath("$.result").isEqualTo("1");
        }

        @Test
        @DisplayName("Коды ошибок")
        void testErrors() {
            check("1/0", "DIVISION_BY_ZERO");
            check("sqrt(-1)", "DOMAIN_ERROR");
            check("2+*3", "SYNTAX_ERROR");
            check("(1+2", "SYNTAX_ERROR");
            check("", "INVALID_INPUT");
            check("1+".repeat(300), "INVALID_INPUT");
            check("(".repeat(101) + "1" + ")".repeat(101), "INVALID_INPUT");
        }

        @Test
        @DisplayName("Неверный angleUnit и пустое тело — 400")
        void testBadBody() {
            calculate(client, "1", "GRAD", newSession()).expectStatus().isBadRequest()
                    .expectBody().jsonPath("$.error").isEqualTo("INVALID_INPUT");
            client.post().uri("/api/v1/calculation").contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .exchange().expectStatus().isBadRequest();
        }

        private void check(String expression, String code) {
            calculate(client, expression, null, newSession()).expectStatus().isEqualTo(HttpStatus.BAD_REQUEST)
                    .expectBody().jsonPath("$.error").isEqualTo(code).jsonPath("$.message").isNotEmpty();
        }
    }

    @Nested
    @DisplayName("Сессия")
    class Session {

        @Test
        @DisplayName("Новая cookie: HttpOnly, SameSite=Lax; существующая не перевыдаётся")
        void testCookie() {
            var cookie = calculate(client, "1+1", null, null).expectStatus().isOk()
                    .returnResult(String.class).getResponseCookies().getFirst(SESSION_COOKIE);
            assertThat(cookie).isNotNull();
            assertThat(UUID.fromString(cookie.getValue())).isNotNull();
            assertThat(cookie.isHttpOnly()).isTrue();
            assertThat(cookie.getSameSite()).isEqualTo("Lax");
            var again = calculate(client, "1+1", null, cookie.getValue()).returnResult(String.class);
            assertThat(again.getResponseCookies().getFirst(SESSION_COOKIE)).isNull();
        }

        @Test
        @DisplayName("Невалидная cookie заменяется новой")
        void testInvalidCookie() {
            var result = calculate(client, "1+1", null, "not-a-uuid").expectStatus().isOk()
                    .returnResult(String.class);
            assertThat(result.getResponseCookies().getFirst(SESSION_COOKIE)).isNotNull();
        }

        @Test
        @DisplayName("История изолирована между сессиями")
        void testIsolation() {
            String a = newSession();
            String b = newSession();
            calculate(client, "1+1", null, a).expectStatus().isOk();
            awaitHistorySize(a, 1);
            calculate(client, "2+2", null, b).expectStatus().isOk();
            awaitHistorySize(b, 1);
            assertThat(history(a)).containsExactly("1+1");
            assertThat(history(b)).containsExactly("2+2");
        }
    }

    @Nested
    @DisplayName("История")
    class History {

        @Test
        @DisplayName("От новых к старым, в историю идут только успешные вычисления")
        void testOrderAndErrors() {
            String s = newSession();
            calculate(client, "1+1", null, s).expectStatus().isOk();
            awaitHistorySize(s, 1);
            calculate(client, "1/0", null, s).expectStatus().isBadRequest();
            calculate(client, "2+2", null, s).expectStatus().isOk();
            awaitHistorySize(s, 2);
            assertThat(history(s)).containsExactly("2+2", "1+1");
        }

        @Test
        @DisplayName("55 вычислений — в истории ровно 50 последних")
        void testLimit() {
            String s = newSession();
            for (int i = 1; i <= 55; i++) {
                calculate(client, i + "+0", null, s).expectStatus().isOk();
                if (i % 5 == 0) {
                    final int n = i;
                    await().atMost(Duration.ofSeconds(10))
                            .untilAsserted(() -> assertThat(history(s).get(0)).isEqualTo(n + "+0"));
                }
            }
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                List<String> h = history(s);
                assertThat(h).hasSize(50);
                assertThat(h.get(0)).isEqualTo("55+0");
                assertThat(h.get(49)).isEqualTo("6+0");
            });
        }

        @Test
        @DisplayName("limit ограничивает выдачу")
        void testLimitParam() {
            String s = newSession();
            for (int i = 1; i <= 3; i++) {
                calculate(client, i + "+0", null, s).expectStatus().isOk();
                awaitHistorySize(s, i);
            }
            client.get().uri("/api/v1/history?limit=2").cookie(SESSION_COOKIE, s).exchange()
                    .expectBody().jsonPath("$.length()").isEqualTo(2);
        }

        @Test
        @DisplayName("DELETE очищает только свою сессию")
        void testDelete() {
            String a = newSession();
            String b = newSession();
            calculate(client, "1+1", null, a).expectStatus().isOk();
            calculate(client, "2+2", null, b).expectStatus().isOk();
            awaitHistorySize(a, 1);
            awaitHistorySize(b, 1);
            client.delete().uri("/api/v1/history").cookie(SESSION_COOKIE, a).exchange()
                    .expectStatus().isNoContent();
            assertThat(history(a)).isEmpty();
            assertThat(history(b)).hasSize(1);
        }
    }
}
