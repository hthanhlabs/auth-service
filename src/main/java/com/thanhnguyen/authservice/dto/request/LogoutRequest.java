package com.thanhnguyen.authservice.dto.request;

public record LogoutRequest(
        String refreshToken
) {
}
