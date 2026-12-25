package com.thanhnguyen.authservice.dto.response;

import com.thanhnguyen.authservice.service.model.TokenPair;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record TokenResponse(
        String tokenType,
        String accessToken,
        Instant issuedAt,
        long accessExpiresInSeconds,
        Instant accessExpiresAt,
        String refreshToken,
        long refreshExpiresInSeconds,
        Instant refreshExpiresAt,
        UserSummary user
) {
    public record UserSummary(
            UUID id,
            String username,
            String email,
            Set<String> roles
    ) {
    }

    public static TokenResponse from(TokenPair pair, Instant issuedAt, long refreshExpiresInSeconds, Set<String> roles) {
        return new TokenResponse(
                pair.tokenType(),
                pair.accessToken(),
                issuedAt,
                pair.accessExpiresInSeconds(),
                pair.accessExpiresAt(),
                pair.refreshToken(),
                refreshExpiresInSeconds,
                pair.refreshExpiresAt(),
                new UserSummary(pair.userId(), pair.username(), pair.email(), roles)
        );
    }
}
