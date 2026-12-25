package com.thanhnguyen.authservice.security;

import com.thanhnguyen.authservice.config.JwtProperties;
import com.thanhnguyen.authservice.domain.entity.Role;
import com.thanhnguyen.authservice.domain.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-key-at-least-32-bytes";

    private final User user = User.builder()
            .id(UUID.randomUUID())
            .tokenVersion(3L)
            .roles(Set.of(Role.builder().name("ROLE_USER").build()))
            .build();

    @Test
    void tokenContainsExpectedClaims() {
        JwtService service = service(SECRET, 900);

        Claims claims = service.parseAndValidate(service.generatedAccessToken(user).token());

        assertThat(claims.getSubject()).isEqualTo(user.getId().toString());
        assertThat(claims.getId()).isNotBlank();
        assertThat(claims.get("roles", List.class)).containsExactly("ROLE_USER");
        assertThat(claims.get("ver", Number.class).longValue()).isEqualTo(3L);
    }

    @Test
    void rejectsTokenSignedWithAnotherSecret() {
        String forged = service("another-secret-key-at-least-32-bytes!!", 900)
                .generatedAccessToken(user).token();

        assertThatThrownBy(() -> service(SECRET, 900).parseAndValidate(forged))
                .isInstanceOf(SignatureException.class);
    }

    @Test
    void rejectsExpiredToken() {
        JwtService service = service(SECRET, -60);
        String expired = service.generatedAccessToken(user).token();

        assertThatThrownBy(() -> service.parseAndValidate(expired))
                .isInstanceOf(ExpiredJwtException.class);
    }

    private JwtService service(String secret, long ttlSeconds) {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(secret);
        properties.setAccessTokenTtlSeconds(ttlSeconds);
        return new JwtService(properties);
    }
}
