package com.thanhnguyen.authservice.security;

import java.time.Instant;

public record GeneratedAccessToken(
        String token,
        String jti,
        Instant expiresAt,
        long expiresInSeconds
) {
}
