package com.rentora.privacy;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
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
    @ApiResponse(responseCode = "200", description = "data.json, README.txt and your photos",
            content = @Content(mediaType = "application/zip", schema = @Schema(type = "string", format = "binary")))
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
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestDeletion(@AuthenticationPrincipal Jwt jwt) {
        deletion.requestCode(UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DeleteRequest request) {
        // Every session is gone server-side; the web app then logs out, which clears the refresh cookie.
        deletion.delete(UUID.fromString(jwt.getSubject()), request.code());
    }

    public record DeleteRequest(@NotBlank @Pattern(regexp = "\\s*\\d{6}\\s*") String code) {}
}
