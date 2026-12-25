package com.thanhnguyen.authservice.config;

import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.nio.charset.StandardCharsets;


//Đọc trực tiếp các cấu hình app.jwt.* (secret, access-token-ttl-seconds, refresh-token-ttl-days)
// và kiểm tra secret ngay khi khởi động

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    @NotBlank
    private String secret;

    @Positive
    private Long accessTokenTtlSeconds = 900L;

    @Positive
    private Long refreshTokenTtlDays = 7L;

    @PostConstruct
    void validateSecret() {
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes for HS256");
        }
    }
}
