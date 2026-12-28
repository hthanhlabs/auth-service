package com.thanhnguyen.authservice.controller;

import com.thanhnguyen.authservice.config.JwtProperties;
import com.thanhnguyen.authservice.domain.entity.User;
import com.thanhnguyen.authservice.dto.request.AssignRoleRequest;
import com.thanhnguyen.authservice.dto.request.LoginRequest;
import com.thanhnguyen.authservice.dto.request.LogoutRequest;
import com.thanhnguyen.authservice.dto.request.RefreshTokenRequest;
import com.thanhnguyen.authservice.dto.request.RegisterRequest;
import com.thanhnguyen.authservice.dto.response.ApiResponse;
import com.thanhnguyen.authservice.dto.response.TokenResponse;
import com.thanhnguyen.authservice.dto.response.UserSummaryResponse;
import com.thanhnguyen.authservice.service.AuthService;
import com.thanhnguyen.authservice.service.model.TokenPair;
import com.thanhnguyen.authservice.web.RequestTraceResolver;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final JwtProperties jwtProperties;
    private final RequestTraceResolver traceResolver;

    private static final String ROLE_ADMIN = "ROLE_ADMIN";
    private static final String HEADER_USER_ROLES = "X-User-Roles";

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserSummaryResponse>> register(
            @Valid @RequestBody RegisterRequest request,
            ServerHttpRequest httpRequest
    ) {
        String traceId = traceResolver.resolveTraceId(httpRequest);
        User created = authService.register(request.username(), request.email(), request.password());

        ApiResponse<UserSummaryResponse> body = ApiResponse.success(
                HttpStatus.CREATED.value(),
                "AUTH_REGISTER_SUCCESS",
                "User registered successfully",
                UserSummaryResponse.from(created),
                httpRequest.getPath().value(),
                traceId
        );

        return ResponseEntity.status(HttpStatus.CREATED)
                .header(RequestTraceResolver.HEADER_TRACE_ID, traceId)
                .body(body);
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<TokenResponse>> login(
            @Valid @RequestBody LoginRequest request,
            ServerHttpRequest httpRequest
    ) {
        String traceId = traceResolver.resolveTraceId(httpRequest);
        Instant issuedAt = Instant.now();
        TokenPair pair = authService.login(request.identifier(), request.password());
        Set<String> roles = extractRoles(pair);

        TokenResponse tokenResponse = TokenResponse.from(
                pair,
                issuedAt,
                jwtProperties.getRefreshTokenTtlDays() * 86400L,
                roles
        );

        ApiResponse<TokenResponse> body = ApiResponse.success(
                HttpStatus.OK.value(),
                "AUTH_LOGIN_SUCCESS",
                "Authenticated successfully",
                tokenResponse,
                httpRequest.getPath().value(),
                traceId
        );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(RequestTraceResolver.HEADER_TRACE_ID, traceId)
                .body(body);
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<TokenResponse>> refresh(
            @Valid @RequestBody RefreshTokenRequest request,
            ServerHttpRequest httpRequest
    ) {
        String traceId = traceResolver.resolveTraceId(httpRequest);
        Instant issuedAt = Instant.now();
        TokenPair pair = authService.refresh(request.refreshToken());
        Set<String> roles = extractRoles(pair);

        TokenResponse tokenResponse = TokenResponse.from(
                pair,
                issuedAt,
                jwtProperties.getRefreshTokenTtlDays() * 86400L,
                roles
        );

        ApiResponse<TokenResponse> body = ApiResponse.success(
                HttpStatus.OK.value(),
                "AUTH_REFRESH_SUCCESS",
                "Token refreshed successfully",
                tokenResponse,
                httpRequest.getPath().value(),
                traceId
        );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(RequestTraceResolver.HEADER_TRACE_ID, traceId)
                .body(body);
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestBody(required = false) LogoutRequest request,
            ServerHttpRequest httpRequest
    ) {
        String traceId = traceResolver.resolveTraceId(httpRequest);
        String rawRefreshToken = request != null ? request.refreshToken() : null;
        authService.logout(authorizationHeader, rawRefreshToken);

        ApiResponse<Void> body = ApiResponse.success(
                HttpStatus.OK.value(),
                "AUTH_LOGOUT_SUCCESS",
                "Logged out and revoked active tokens successfully",
                null,
                httpRequest.getPath().value(),
                traceId
        );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(RequestTraceResolver.HEADER_TRACE_ID, traceId)
                .body(body);
    }

    @PostMapping("/users/{userId}/roles")
    public ResponseEntity<ApiResponse<UserSummaryResponse>> assignRole(
            @PathVariable UUID userId,
            @Valid @RequestBody AssignRoleRequest request,
            @RequestHeader(value = HEADER_USER_ROLES, required = false) String callerRoles,
            ServerHttpRequest httpRequest
    ) {
        String traceId = traceResolver.resolveTraceId(httpRequest);

        requireAdmin(callerRoles);

        User updated = authService.assignRole(userId, request.role());

        ApiResponse<UserSummaryResponse> body = ApiResponse.success(
                HttpStatus.OK.value(),
                "AUTH_ROLE_ASSIGNED",
                "Role assigned successfully",
                UserSummaryResponse.from(updated),
                httpRequest.getPath().value(),
                traceId
        );

        return ResponseEntity.ok()
                .header(RequestTraceResolver.HEADER_TRACE_ID, traceId)
                .body(body);
    }

    @DeleteMapping("/users/{userId}/roles/{role}")
    public ResponseEntity<ApiResponse<UserSummaryResponse>> removeRole(
            @PathVariable UUID userId,
            @PathVariable String role,
            @RequestHeader(value = HEADER_USER_ROLES, required = false) String callerRoles,
            ServerHttpRequest httpRequest
    ) {
        String traceId = traceResolver.resolveTraceId(httpRequest);
        requireAdmin(callerRoles);

        User updated = authService.removeRole(userId, role);

        ApiResponse<UserSummaryResponse> body = ApiResponse.success(
                HttpStatus.OK.value(),
                "AUTH_ROLE_REMOVED",
                "Role removed successfully",
                UserSummaryResponse.from(updated),
                httpRequest.getPath().value(),
                traceId
        );

        return ResponseEntity.ok()
                .header(RequestTraceResolver.HEADER_TRACE_ID, traceId)
                .body(body);
    }

    private void requireAdmin(String callerRoles) {
        if (callerRoles == null || !Set.of(callerRoles.split(",")).contains(ROLE_ADMIN)) {
            throw new AccessDeniedException("Chi ROLE_ADMIN duoc phep thao tac role");
        }
    }

    private Set<String> extractRoles(TokenPair pair) {
        return pair.roles() == null ? Set.of() : Set.copyOf(pair.roles());
    }
}
