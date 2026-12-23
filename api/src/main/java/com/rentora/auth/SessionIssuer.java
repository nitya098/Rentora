package com.rentora.auth;

import com.rentora.auth.AuthController.SessionResponse;
import com.rentora.auth.token.AccessTokenService;
import com.rentora.auth.token.AccessTokenService.IssuedAccessToken;
import com.rentora.auth.token.RefreshTokenService;
import com.rentora.auth.token.RefreshTokenService.IssuedRefreshToken;
import com.rentora.user.User;
import com.rentora.user.UserResponses;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/**
 * Turns a signed-in user into a session response: a short-lived access token in the body and the refresh token
 * in an HttpOnly cookie limited to {@code /api/v1/auth}. Used by login, refresh and the demo (ADR 0004, 0018).
 */
@Component
public class SessionIssuer {

    static final String COOKIE_PATH = "/api/v1/auth";

    private final AccessTokenService accessTokens;
    private final RefreshTokenService refreshTokens;
    private final AuthProperties properties;
    private final UserResponses responses;

    public SessionIssuer(AccessTokenService accessTokens, RefreshTokenService refreshTokens, AuthProperties properties,
            UserResponses responses) {
        this.accessTokens = accessTokens;
        this.refreshTokens = refreshTokens;
        this.properties = properties;
        this.responses = responses;
    }

    /** Starts a new session (a new refresh-token family) for {@code user}. */
    public ResponseEntity<SessionResponse> start(User user, boolean isNewUser, String userAgent, String ip) {
        return respond(user, isNewUser, refreshTokens.startSession(user.getId(), userAgent, ip));
    }

    /** The response for a session whose refresh token was just issued or rotated. */
    public ResponseEntity<SessionResponse> respond(User user, boolean isNewUser, IssuedRefreshToken refresh) {
        IssuedAccessToken access = accessTokens.issue(user);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(refresh.value(), properties.refreshTokenTtl()).toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new SessionResponse(access.value(), "Bearer", access.expiresInSeconds(), isNewUser, responses.of(user)));
    }

    /** A cookie that clears the refresh token. */
    public ResponseCookie clearCookie() {
        return refreshCookie("", Duration.ZERO);
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        AuthProperties.Cookie cookie = properties.cookie();
        return ResponseCookie.from(cookie.name(), value)
                .httpOnly(true)
                .secure(cookie.secure())
                .sameSite(cookie.sameSite())
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }
}
