package com.rentora.demo;

import com.rentora.auth.AuthController.SessionResponse;
import com.rentora.auth.SessionIssuer;
import com.rentora.common.web.ApiException;
import com.rentora.common.web.CurrentUser;
import com.rentora.common.web.PublicEndpoint;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The one-click demo (ADR 0018). Starting or switching sets the session cookie, so like refresh and logout these
 * require the {@code X-Rentora-Client: web} header: another site can't sign a visitor into the demo in the
 * background and replace their real session.
 */
@RestController
@RequestMapping("/api/v1/demo")
public class DemoController {

    private static final String CLIENT_HEADER = "X-Rentora-Client";

    private final DemoService demo;
    private final SessionIssuer sessions;

    public DemoController(DemoService demo, SessionIssuer sessions) {
        this.demo = demo;
        this.sessions = sessions;
    }

    /**
     * @param enabled whether this server offers the demo
     * @param lifetimeMinutes how long a demo lasts before it is deleted
     */
    public record DemoInfo(boolean enabled, long lifetimeMinutes) {}

    public record StartRequest(@NotNull DemoService.Role role) {}

    @PublicEndpoint("shows only whether the demo is available")
    @GetMapping
    public DemoInfo info() {
        return new DemoInfo(demo.enabled(), demo.lifetime().toMinutes());
    }

    @PublicEndpoint("creates fictional accounts only; rate limited per IP and capped overall")
    @PostMapping
    @ApiResponse(responseCode = "200", description = "Signed in to a new demo sandbox; the refresh-token cookie is set")
    public ResponseEntity<SessionResponse> start(@RequestHeader(name = CLIENT_HEADER, required = false) String client,
            @Valid @RequestBody StartRequest body, HttpServletRequest request) {
        requireWebClient(client);
        DemoService.DemoAccount account = demo.start(body.role(), request.getRemoteAddr());
        return sessions.start(account.user(), false, request.getHeader(HttpHeaders.USER_AGENT), request.getRemoteAddr());
    }

    /** Signs in as the other side of the caller's demo tenancy. */
    @PostMapping("/switch")
    public ResponseEntity<SessionResponse> switchSides(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader(name = CLIENT_HEADER, required = false) String client, HttpServletRequest request) {
        requireWebClient(client);
        DemoService.DemoAccount account = demo.switchSides(CurrentUser.id(jwt));
        return sessions.start(account.user(), false, request.getHeader(HttpHeaders.USER_AGENT), request.getRemoteAddr());
    }

    /** Deletes the caller's demo sandbox now, and signs them out. */
    @DeleteMapping
    @ApiResponse(responseCode = "204", description = "Deleted; the refresh-token cookie is cleared")
    public ResponseEntity<Void> end(@AuthenticationPrincipal Jwt jwt) {
        demo.end(CurrentUser.id(jwt));
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, sessions.clearCookie().toString()).build();
    }

    private static void requireWebClient(String client) {
        if (!"web".equals(client)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Missing client header", "Request rejected.");
        }
    }
}
