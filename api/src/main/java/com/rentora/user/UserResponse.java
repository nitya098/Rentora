package com.rentora.user;

import java.time.Instant;
import java.util.UUID;

/** The user as the API exposes them. Never return the entity itself. */
public record UserResponse(UUID id, String email, String displayName, Instant createdAt, boolean admin) {

    public static UserResponse from(User user) {
        return from(user, false);
    }

    /** @param admin whether the user can open the admin panel (only reported on {@code /me}) */
    public static UserResponse from(User user, boolean admin) {
        return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.getCreatedAt(), admin);
    }
}
