package com.thanhnguyen.authservice.dto.request;

import jakarta.validation.constraints.NotBlank;

public record AssignRoleRequest(
        @NotBlank(message = "Role la bat buoc")
        String role
) {
}
