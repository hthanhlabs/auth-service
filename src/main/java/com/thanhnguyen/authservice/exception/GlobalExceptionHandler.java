package com.thanhnguyen.authservice.exception;

import com.thanhnguyen.authservice.dto.response.ApiErrorResponse;
import com.thanhnguyen.authservice.exception.AuthExceptions.*;
import com.thanhnguyen.authservice.web.RequestTraceResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebInputException;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
@RequiredArgsConstructor
@Slf4j
public class GlobalExceptionHandler {

    private final RequestTraceResolver traceResolver;

    @ExceptionHandler(WebExchangeBindException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(
            WebExchangeBindException ex,
            ServerHttpRequest request
    ) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        return buildError(
                HttpStatus.BAD_REQUEST,
                "AUTH_VALIDATION_FAILED",
                "Request validation failed",
                request,
                errors
        );
    }

    @ExceptionHandler(DuplicateAccountException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateAccount(
            DuplicateAccountException ex,
            ServerHttpRequest request
    ) {
        return buildError(
                HttpStatus.CONFLICT,
                "AUTH_DUPLICATE_ACCOUNT",
                ex.getMessage(),
                request,
                null
        );
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidCredentials(
            InvalidCredentialsException ex,
            ServerHttpRequest request
    ) {
        return buildError(
                HttpStatus.UNAUTHORIZED,
                "AUTH_INVALID_CREDENTIALS",
                ex.getMessage(),
                request,
                null
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrityViolation(
            org.springframework.dao.DataIntegrityViolationException ex,
            ServerHttpRequest request
     ) {
        log.warn("Unique constraint violated during write path={}", request.getPath().value());
        return buildError(
                HttpStatus.CONFLICT,
                "AUTH_DUPLICATE_ACCOUNT",
                "Username hoac Email da ton tai",
                request,
                null
        );
    }

    @ExceptionHandler(TokenReuseDetectedException.class)
    public ResponseEntity<ApiErrorResponse> handleTokenReuse(
            TokenReuseDetectedException ex,
            ServerHttpRequest request
    ) {
        return buildError(
                HttpStatus.UNAUTHORIZED,
                "AUTH_TOKEN_REUSE_DETECTED",
                ex.getMessage(),
                request,
                null
        );
    }

    @ExceptionHandler(InvalidTokenException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidToken(
            InvalidTokenException ex,
            ServerHttpRequest request
    ) {
        return buildError(
                HttpStatus.UNAUTHORIZED,
                "AUTH_INVALID_TOKEN",
                ex.getMessage(),
                request,
                null
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(
            org.springframework.security.access.AccessDeniedException ex,
            ServerHttpRequest request
    ) {
        return buildError(HttpStatus.FORBIDDEN, "AUTH_ACCESS_DENIED", ex.getMessage(), request, null);
    }

    @ExceptionHandler(InvalidRoleOperationException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidRoleOperation(
            InvalidRoleOperationException ex,
            ServerHttpRequest request
    ) {
        return buildError(HttpStatus.CONFLICT, "AUTH_INVALID_ROLE_OPERATION", ex.getMessage(), request, null);
    }

    @ExceptionHandler(AccountNotActiveException.class)
    public ResponseEntity<ApiErrorResponse> handleAccountNotActive(
            AccountNotActiveException ex,
            ServerHttpRequest request
    ) {
        return buildError(
                HttpStatus.LOCKED,
                "AUTH_ACCOUNT_NOT_ACTIVE",
                ex.getMessage(),
                request,
                null
        );
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            ResourceNotFoundException ex,
            ServerHttpRequest request
    ) {
        return buildError(
                HttpStatus.NOT_FOUND,
                "AUTH_RESOURCE_NOT_FOUND",
                ex.getMessage(),
                request,
                null
        );
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiErrorResponse> handleStatus(
            ResponseStatusException ex,
            ServerHttpRequest request
    ) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        return buildError(status, "AUTH_REQUEST_ERROR", status.getReasonPhrase(), request, null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleGeneric(
            Exception ex,
            ServerHttpRequest request
    ) {
        log.error("Unhandled error path={}", request.getPath().value(), ex);
        return buildError(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "AUTH_INTERNAL_ERROR",
                "Unexpected internal error",
                request,
                null
        );
    }

    private ResponseEntity<ApiErrorResponse> buildError(
            HttpStatus status,
            String code,
            String message,
            ServerHttpRequest request,
            Map<String, String> fieldErrors
    ) {
        if (status.is4xxClientError()) {
            log.warn("Request rejected status={} code={} path={}",
                    status.value(), code, request != null ? request.getPath().value() : null);
        }
        String traceId = traceResolver.resolveTraceId(request);
        ApiErrorResponse body = ApiErrorResponse.of(
                status.value(),
                code,
                message,
                request != null ? request.getPath().value() : null,
                traceId,
                fieldErrors
        );

        return ResponseEntity.status(status)
                .cacheControl(CacheControl.noStore())
                .header(RequestTraceResolver.HEADER_TRACE_ID, traceId)
                .body(body);
    }

    @ExceptionHandler(ServerWebInputException.class)
    public ResponseEntity<ApiErrorResponse> handleWebInput(
            ServerWebInputException ex,
            ServerHttpRequest request
    ) {
        String message = ex.getReason() != null ? ex.getReason() : "Malformed or missing request input";
        return buildError(
                HttpStatus.BAD_REQUEST,
                "AUTH_INVALID_INPUT",
                message,
                request,
                null
        );
    }
}
