package com.thanhnguyen.authservice.dto.request;

import jakarta.validation.constraints.NotBlank;

public record RefreshTokenRequest(
        @NotBlank(message = "Refresh token la bat buoc")
        String refreshToken
) {
}
