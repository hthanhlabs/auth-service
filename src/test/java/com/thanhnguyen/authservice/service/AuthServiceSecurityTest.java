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

import com.thanhnguyen.authservice.domain.entity.Role;
import com.thanhnguyen.authservice.domain.entity.User;
import com.thanhnguyen.authservice.exception.AuthExceptions.InvalidRoleOperationException;
import com.thanhnguyen.authservice.exception.AuthExceptions.ResourceNotFoundException;

import static org.assertj.core.api.Assertions.assertThat;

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

    @Test
    void assignRoleAddsNewRole() {
        TokenPair pair = registerAndLogin();

        User updated = authService.assignRole(pair.userId(), "ROLE_REVIEWER");

        assertThat(updated.getRoles())
                .extracting(Role::getName)
                .containsExactlyInAnyOrder("ROLE_USER", "ROLE_REVIEWER");
    }

    @Test
    void assignRoleIsIdempotentWhenAlreadyAssigned() {
        TokenPair pair = registerAndLogin();
        authService.assignRole(pair.userId(), "ROLE_REVIEWER");

        User updated = authService.assignRole(pair.userId(), "ROLE_REVIEWER");

        assertThat(updated.getRoles())
                .extracting(Role::getName)
                .containsExactlyInAnyOrder("ROLE_USER", "ROLE_REVIEWER");
    }

    @Test
    void assignRoleThrowsWhenRoleDoesNotExist() {
        TokenPair pair = registerAndLogin();

        assertThatThrownBy(() -> authService.assignRole(pair.userId(), "ROLE_NOT_EXIST"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void removeRoleCannotRemoveBaseRole() {
        TokenPair pair = registerAndLogin();

        assertThatThrownBy(() -> authService.removeRole(pair.userId(), "ROLE_USER"))
                .isInstanceOf(InvalidRoleOperationException.class);
    }

    @Test
    void removeRoleRemovesNonBaseRole() {
        TokenPair pair = registerAndLogin();
        authService.assignRole(pair.userId(), "ROLE_REVIEWER");

        User updated = authService.removeRole(pair.userId(), "ROLE_REVIEWER");

        assertThat(updated.getRoles())
                .extracting(Role::getName)
                .containsExactly("ROLE_USER");
    }

    @Test
    void removeRoleIsIdempotentWhenNotAssigned() {
        TokenPair pair = registerAndLogin();

        User updated = authService.removeRole(pair.userId(), "ROLE_REVIEWER");

        assertThat(updated.getRoles())
                .extracting(Role::getName)
                .containsExactly("ROLE_USER");
    }
}
