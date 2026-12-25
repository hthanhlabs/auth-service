package com.thanhnguyen.authservice.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Username la bat buoc")
        @Size(min = 3, max = 50, message = "Username phai tu 3 - 50 ky tu")
        String username,

        @NotBlank(message = "Email la bat buoc")
        @Email(message = "Email khong dung dinh dang")
        @Size(max = 150, message = "Email khong duoc vuot qua 150 ky tu")
        String email,

        @NotBlank(message = "Password la bat buoc")
        @Size(min = 8, max = 100, message = "Password phai tu 8 - 100 ky tu")
        String password
) {
}
