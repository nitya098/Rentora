package com.rentora.user;

import java.time.Instant;
import java.util.UUID;

/** The user as the API exposes them. Never return the entity itself. */
public record UserResponse(UUID id, String email, String displayName, Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.getCreatedAt());
    }
}
