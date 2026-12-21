package com.rentora.common.web;

import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;

/** The signed-in user's ID, taken from the verified access token's subject. */
public final class CurrentUser {

    private CurrentUser() {}

    public static UUID id(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
