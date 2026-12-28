package com.thanhnguyen.authservice.service;

import com.thanhnguyen.authservice.exception.AuthExceptions.InvalidTokenException;
import com.thanhnguyen.authservice.exception.AuthExceptions.TokenReuseDetectedException;
import com.thanhnguyen.authservice.service.model.TokenPair;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class AuthServiceSecurityTest {

    private static final String PASSWORD = "Passw0rd!123";

    @Autowired
    private AuthService authService;

    @MockitoBean
    private RevokedTokenCacheService revokedTokenCacheService; // không cần Redis

    @Test
    void logoutRevokesRefreshToken() {
        TokenPair pair = registerAndLogin();

        authService.logout(null, pair.refreshToken());

        verify(revokedTokenCacheService)
                .publishTokenVersion(eq(pair.userId()), eq(1L), any(Duration.class));

        assertThatThrownBy(() -> authService.refresh(pair.refreshToken()))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void logoutWithoutAnyTokenDoesNothing() {
        assertThatCode(() -> authService.logout(null, null)).doesNotThrowAnyException();
    }

    @Test
    void reusingRefreshTokenRevokesWholeFamily() {
        TokenPair first = registerAndLogin();
        TokenPair second = authService.refresh(first.refreshToken());

        assertThatThrownBy(() -> authService.refresh(first.refreshToken()))
                .isInstanceOf(TokenReuseDetectedException.class);

        assertThatThrownBy(() -> authService.refresh(second.refreshToken()))
                .isInstanceOf(InvalidTokenException.class);
    }

    private TokenPair registerAndLogin() {
        String username = "u" + UUID.randomUUID().toString().substring(0, 8);
        authService.register(username, username + "@example.com", PASSWORD);
        return authService.login(username, PASSWORD);
    }
}
