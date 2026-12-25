package com.thanhnguyen.authservice.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
        boolean success,
        int status,
        String code,
        String message,
        String path,
        String traceId,
        Instant timestamp,
        Map<String, String> fieldErrors
) {
    public static ApiErrorResponse of(
            int status,
            String code,
            String message,
            String path,
            String traceId,
            Map<String, String> fieldErrors
    ) {
        return new ApiErrorResponse(false, status, code, message, path, traceId, Instant.now(), fieldErrors);
    }
}
