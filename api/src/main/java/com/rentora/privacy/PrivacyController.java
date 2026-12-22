package com.rentora.privacy;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's data rights: download everything, or delete the account. */
@RestController
@RequestMapping("/api/v1/me")
public class PrivacyController {

    private final DataExport export;
    private final AccountDeletion deletion;

    public PrivacyController(DataExport export, AccountDeletion deletion) {
        this.export = export;
        this.deletion = deletion;
    }

    /** A ZIP of the user's data and photos. Collected first, so a failure is a normal error, not a broken ZIP. */
    @GetMapping("/export")
    public void download(@AuthenticationPrincipal Jwt jwt, HttpServletResponse response) throws IOException {
        UUID userId = UUID.fromString(jwt.getSubject());
        export.checkRateLimit(userId);
        DataExport.Export collected = export.collect(userId);
        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"rentora-data-%s.zip\"".formatted(LocalDate.now(ZoneOffset.UTC)));
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        export.write(collected, response.getOutputStream());
    }

    @GetMapping("/delete")
    public AccountDeletion.Preview deletionPreview(@AuthenticationPrincipal Jwt jwt) {
        return deletion.preview(UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/delete/request")
    public ResponseEntity<Void> requestDeletion(@AuthenticationPrincipal Jwt jwt) {
        deletion.requestCode(UUID.fromString(jwt.getSubject()));
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/delete")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DeleteRequest request) {
        deletion.delete(UUID.fromString(jwt.getSubject()), request.code());
        // Every session is gone server-side; the web app then logs out, which clears the refresh cookie.
        return ResponseEntity.noContent().build();
    }

    public record DeleteRequest(@NotBlank @Pattern(regexp = "\\s*\\d{6}\\s*") String code) {}
}
