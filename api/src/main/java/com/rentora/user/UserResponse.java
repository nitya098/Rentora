package com.rentora.user;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The user as the API exposes them. Never return the entity itself.
 *
 * @param termsAccepted whether they accepted the current terms ({@link Terms#CURRENT_VERSION})
 * @param demo set for the fictional accounts of a demo sandbox, null for real ones
 */
public record UserResponse(
        UUID id,
        String email,
        @Nullable String displayName,
        Instant createdAt,
        boolean admin,
        boolean termsAccepted,
        @Nullable String termsVersion,
        @Nullable Instant termsAcceptedAt,
        String currentTermsVersion,
        @Nullable Demo demo) {

    /**
     * A demo sandbox account.
     *
     * @param role which side of the demo tenancy this account plays
     * @param expiresAt when the sandbox and everything in it is deleted
     * @param otherName the other party's name, for switching sides
     */
    public record Demo(@Schema(allowableValues = {"TENANT", "LANDLORD"}) String role, Instant expiresAt, String otherName) {}

    /** Use {@link UserResponses#of}, which fills in the admin flag and the demo sandbox. */
    static UserResponse from(User user, boolean admin, @Nullable Demo demo) {
        return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.getCreatedAt(), admin,
                Terms.CURRENT_VERSION.equals(user.getTermsVersion()), user.getTermsVersion(),
                user.getTermsAcceptedAt(), Terms.CURRENT_VERSION, demo);
    }
}
