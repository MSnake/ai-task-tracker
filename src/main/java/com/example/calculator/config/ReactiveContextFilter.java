package com.example.calculator.config;

import java.time.Duration;
import java.util.UUID;

import com.example.calculator.utils.ContextUtil;
import com.example.calculator.utils.RequestHeaderUtils;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseCookie;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;

/**
 * Определяет анонимную сессию (cookie {@code CALC_SESSION}) и кладёт её в Reactor Context.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ReactiveContextFilter implements WebFilter {

    private static final Duration COOKIE_MAX_AGE = Duration.ofDays(365);

    @Override
    @NonNull
    public Mono<Void> filter(@NonNull ServerWebExchange exchange, @NonNull WebFilterChain chain) {
        UUID existing = RequestHeaderUtils.parseSessionId(exchange.getRequest().getCookies()).orElse(null);
        UUID sessionId = existing != null ? existing : UUID.randomUUID();
        if (existing == null) {
            exchange.getResponse().addCookie(ResponseCookie.from(RequestHeaderUtils.SESSION_COOKIE, sessionId.toString())
                    .httpOnly(true)
                    .sameSite("Lax")
                    .path("/")
                    .maxAge(COOKIE_MAX_AGE)
                    .build());
        }
        return chain.filter(exchange)
                .contextWrite(ctx -> ctx
                        .put(ContextUtil.SESSION_ID_KEY, sessionId)
                        .put(ContextUtil.REQUEST_ID_KEY, exchange.getRequest().getId()));
    }
}
