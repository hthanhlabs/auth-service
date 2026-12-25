package com.thanhnguyen.authservice.service;

import com.thanhnguyen.authservice.repository.RefreshTokenRepository;
import com.thanhnguyen.authservice.repository.RevokedAccessTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class TokenCleanupJob {

    private final RefreshTokenRepository refreshTokens;
    private final RevokedAccessTokenRepository revokedTokens;

    @Scheduled(cron = "${app.token-cleanup.cron:0 0 3 * * *}")
    @Transactional
    public void deleteExpiredTokens() {
        Instant now = Instant.now();
        log.info("Token cleanup refresh={} access={}",
                refreshTokens.deleteExpired(now), revokedTokens.deleteExpired(now));
    }
}
