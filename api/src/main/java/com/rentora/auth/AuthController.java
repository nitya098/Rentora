package com.rentora.auth;

import com.rentora.auth.otp.OtpService;
import com.rentora.auth.token.AccessTokenService;
import com.rentora.auth.token.AccessTokenService.IssuedAccessToken;
import com.rentora.auth.token.RefreshTokenService;
import com.rentora.auth.token.RefreshTokenService.IssuedRefreshToken;
import com.rentora.common.web.ApiException;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import com.rentora.user.UserResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Login, token refresh and logout. All endpoints here are public (see {@code SecurityConfig}).
 *
 * <p>The access token goes in the JSON body; the web app keeps it in memory. The refresh token only ever
 * travels in an HttpOnly cookie limited to {@code /api/v1/auth}, so page scripts can't read it.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    /** Required on cookie-authenticated endpoints; see ADR 0004 ("cross-site request forgery"). */
    static final String CLIENT_HEADER = "X-Rentora-Client";

    private static final String COOKIE_PATH = "/api/v1/auth";

    private final OtpService otpService;
    private final AccessTokenService accessTokens;
    private final RefreshTokenService refreshTokens;
    private final UserRepository users;
    private final AuthProperties properties;
    private final com.rentora.config.AdminProperties admin;

    public AuthController(
            OtpService otpService,
            AccessTokenService accessTokens,
            RefreshTokenService refreshTokens,
            UserRepository users,
            AuthProperties properties,
            com.rentora.config.AdminProperties admin) {
        this.admin = admin;
        this.otpService = otpService;
        this.accessTokens = accessTokens;
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.properties = properties;
    }

    /** Always 202, whether or not an account exists, so this can't reveal who uses Rentora. */
    @PostMapping("/otp/request")
    public ResponseEntity<CodeRequestedResponse> requestCode(
            @Valid @RequestBody CodeRequest body, HttpServletRequest request) {
        otpService.requestCode(body.email(), request.getRemoteAddr());
        return ResponseEntity.accepted()
                .body(new CodeRequestedResponse(properties.otp().ttl().toSeconds()));
    }

    @PostMapping("/otp/verify")
    public ResponseEntity<SessionResponse> verifyCode(
            @Valid @RequestBody VerifyRequest body, HttpServletRequest request) {
        OtpService.VerifiedLogin login =
                otpService.verifyCode(body.email(), body.code(), request.getRemoteAddr());
        IssuedRefreshToken refresh = refreshTokens.startSession(
                login.user().getId(), request.getHeader(HttpHeaders.USER_AGENT), request.getRemoteAddr());
        return session(login.user(), login.isNewUser(), refresh);
    }

    @PostMapping("/refresh")
    public ResponseEntity<SessionResponse> refresh(
            @RequestHeader(name = CLIENT_HEADER, required = false) String client,
            @CookieValue(name = "${rentora.auth.cookie.name}", required = false) String refreshToken,
            HttpServletRequest request) {
        requireWebClient(client);
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Not logged in", "Please log in.");
        }
        IssuedRefreshToken next = refreshTokens.rotate(
                refreshToken, request.getHeader(HttpHeaders.USER_AGENT), request.getRemoteAddr());
        User user = users.findById(next.userId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Not logged in", "Please log in."));
        return session(user, false, next);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestHeader(name = CLIENT_HEADER, required = false) String client,
            @CookieValue(name = "${rentora.auth.cookie.name}", required = false) String refreshToken) {
        requireWebClient(client);
        if (refreshToken != null && !refreshToken.isBlank()) {
            refreshTokens.revoke(refreshToken);
        }
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())
                .build();
    }

    private ResponseEntity<SessionResponse> session(User user, boolean isNewUser, IssuedRefreshToken refresh) {
        IssuedAccessToken access = accessTokens.issue(user);
        ResponseCookie cookie = refreshCookie(refresh.value(), properties.refreshTokenTtl());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new SessionResponse(
                        access.value(), "Bearer", access.expiresInSeconds(), isNewUser, UserResponse.from(user, admin.isAdmin(user.getEmail()))));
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

    private static void requireWebClient(String client) {
        if (!"web".equals(client)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Missing client header", "Request rejected.");
        }
    }

    public record CodeRequest(@NotBlank @Email @Size(max = 320) String email) {}

    public record VerifyRequest(
            @NotBlank @Email @Size(max = 320) String email,
            @NotBlank @Pattern(regexp = "\\d{6}", message = "must be 6 digits") String code) {}

    public record CodeRequestedResponse(long expiresInSeconds) {}

    public record SessionResponse(
            String accessToken, String tokenType, long expiresInSeconds, boolean isNewUser, UserResponse user) {}
}
