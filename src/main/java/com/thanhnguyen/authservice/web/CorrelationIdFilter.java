package com.thanhnguyen.authservice.web;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter implements WebFilter {

    public static final String MDC_KEY = "correlationId";

    // Giá trị từ client phải được kiểm tra để tránh chèn rác vào log
    private static final Pattern VALID_ID = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String id = resolve(exchange.getRequest());

        ServerHttpRequest request = exchange.getRequest().mutate()
                .header(RequestTraceResolver.HEADER_CORRELATION_ID, id)
                .build();
        exchange.getResponse().getHeaders()
                .set(RequestTraceResolver.HEADER_CORRELATION_ID, id);

        return chain.filter(exchange.mutate().request(request).build())
                .contextWrite(context -> context.put(MDC_KEY, id));
    }

    private String resolve(ServerHttpRequest request) {
        return Stream.of(
                        RequestTraceResolver.HEADER_CORRELATION_ID,
                        RequestTraceResolver.HEADER_REQUEST_ID,
                        RequestTraceResolver.HEADER_TRACE_ID)
                .map(name -> request.getHeaders().getFirst(name))
                .filter(value -> value != null && VALID_ID.matcher(value).matches())
                .findFirst()
                .orElseGet(() -> UUID.randomUUID().toString());
    }
}
