package com.thanhnguyen.authservice.repository;

import com.thanhnguyen.authservice.domain.entity.RevokedAccessToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface RevokedAccessTokenRepository extends JpaRepository<RevokedAccessToken, String> {
    boolean existsByJtiAndExpiresAtAfter(String jti, Instant now);

    @Modifying
    @Query("DELETE FROM RevokedAccessToken r WHERE r.expiresAt <= :now")
    int deleteExpiredBefore(@Param("now") Instant now);

    @Modifying
    @Query("DELETE FROM RefreshToken t WHERE t.expiresAt < :now")
    int deleteExpired(@Param("now") Instant now);
}
