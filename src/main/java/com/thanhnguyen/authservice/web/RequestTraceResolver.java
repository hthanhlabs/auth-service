package com.thanhnguyen.authservice.web;

import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class RequestTraceResolver {

    public static final String HEADER_CORRELATION_ID = "X-Correlation-Id";
    public static final String HEADER_TRACE_ID = "X-Trace-Id";
    public static final String HEADER_REQUEST_ID = "X-Request-Id";

    public String resolveTraceId(ServerHttpRequest request) {
        String id = request != null ? request.getHeaders().getFirst(HEADER_CORRELATION_ID) : null;
        return id != null ? id : UUID.randomUUID().toString();
    }
}
