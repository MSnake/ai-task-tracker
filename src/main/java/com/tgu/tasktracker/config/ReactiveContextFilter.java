package com.tgu.tasktracker.config;

import com.tgu.tasktracker.utils.ContextUtil;
import com.tgu.tasktracker.utils.RequestHeaderUtils;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;

/**
 * Кладёт идентификатор запроса и клиента в Reactor Context.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ReactiveContextFilter implements WebFilter {

    @Override
    @NonNull
    public Mono<Void> filter(@NonNull ServerWebExchange exchange, @NonNull WebFilterChain chain) {
        String requestId = exchange.getRequest().getId();
        String clientId = RequestHeaderUtils.parseClientId(exchange.getRequest().getHeaders()).orElse(null);
        return chain.filter(exchange)
                .contextWrite(ctx -> {
                    var withRequest = ctx.put(ContextUtil.REQUEST_ID_KEY, requestId);
                    return clientId == null ? withRequest : withRequest.put(ContextUtil.CLIENT_ID_KEY, clientId);
                });
    }
}
