package com.thanhnguyen.authservice.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        int status,
        String code,
        String message,
        T data,
        String path,
        String traceId,
        Instant timestamp
) {
    public static <T> ApiResponse<T> success(
            int status,
            String code,
            String message,
            T data,
            String path,
            String traceId
    ) {
        return new ApiResponse<>(true, status, code, message, data, path, traceId, Instant.now());
    }
}
