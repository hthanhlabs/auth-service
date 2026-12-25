package com.thanhnguyen.authservice.service.model;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record TokenPair(
        String tokenType,
        String accessToken,
        long accessExpiresInSeconds,
        Instant accessExpiresAt,
        String refreshToken,
        Instant refreshExpiresAt,
        UUID userId,
        String username,
        String email,
        Set<String> roles
) {
}
