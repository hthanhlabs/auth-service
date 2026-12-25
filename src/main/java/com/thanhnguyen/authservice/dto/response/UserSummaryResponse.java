package com.thanhnguyen.authservice.dto.response;

import com.thanhnguyen.authservice.domain.entity.User;
import com.thanhnguyen.authservice.domain.model.UserStatus;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public record UserSummaryResponse(
        UUID id,
        String username,
        String email,
        UserStatus status,
        Set<String> roles,
        Instant createdAt
) {
    public static UserSummaryResponse from(User user) {
        Set<String> roleNames = user.getRoles().stream()
                .map(role -> role.getName())
                .sorted()
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new));

        return new UserSummaryResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getStatus(),
                roleNames,
                user.getCreatedAt()
        );
    }
}
