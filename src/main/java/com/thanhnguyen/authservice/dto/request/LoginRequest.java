package com.thanhnguyen.authservice.dto.request;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "Username hoac Email dang trong")
        String identifier,

        @NotBlank(message = "Password dang trong")
        String password
) {
}
