package com.rentora.user;

import com.rentora.common.web.ApiException;
import com.rentora.config.AdminProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's own profile. The user ID always comes from the token, never from the request. */
@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final UserRepository users;
    private final Clock clock;

    private final AdminProperties admin;

    public MeController(UserRepository users, Clock clock, AdminProperties admin) {
        this.admin = admin;
        this.users = users;
        this.clock = clock;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        User user = load(jwt);
        return UserResponse.from(user, admin.isAdmin(user.getEmail()));
    }

    @PatchMapping
    @Transactional
    public UserResponse update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateProfileRequest request) {
        User user = load(jwt);
        user.changeDisplayName(request.displayName().strip(), clock.instant());
        return UserResponse.from(user, admin.isAdmin(user.getEmail()));
    }

    /** Records that the user accepted the terms and privacy notice they were shown. */
    @PostMapping("/terms")
    @Transactional
    public UserResponse acceptTerms(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AcceptTermsRequest request) {
        if (!Terms.CURRENT_VERSION.equals(request.version())) {
            // They saw an older copy (a tab left open across a change): show them the current one first.
            throw new ApiException(HttpStatus.CONFLICT, "Terms have changed",
                    "The terms were updated while this page was open. Reload to read the current version.");
        }
        User user = load(jwt);
        if (!Terms.CURRENT_VERSION.equals(user.getTermsVersion())) {
            user.acceptTerms(request.version(), clock.instant());
        }
        return UserResponse.from(user, admin.isAdmin(user.getEmail()));
    }

    private User load(Jwt jwt) {
        // A valid token for a deleted account is treated like an expired session.
        return users.findById(UUID.fromString(jwt.getSubject()))
                .orElseThrow(() -> new ApiException(
                        HttpStatus.UNAUTHORIZED, "Session expired", "Your session has expired. Please log in again."));
    }

    public record AcceptTermsRequest(@NotBlank @Size(max = 20) String version) {}

    public record UpdateProfileRequest(@NotBlank @Size(max = 100) String displayName) {}
}
