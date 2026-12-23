package com.rentora.verify;

import com.rentora.common.ratelimit.RateLimiter;
import com.rentora.common.web.ApiException;
import com.rentora.common.web.PublicEndpoint;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public: checks a document code. Shows what kind of document it is, when it was issued, the city and its
 * fingerprint; never names, addresses or amounts. The person compares their copy in the browser, so the PDF
 * itself is never uploaded.
 */
@RestController
@RequestMapping("/api/v1/verify")
public class VerifyController {

    static final int PER_IP_PER_MINUTE = 30;

    private final IssuedDocuments documents;
    private final RateLimiter rateLimiter;

    public VerifyController(IssuedDocuments documents, RateLimiter rateLimiter) {
        this.documents = documents;
        this.rateLimiter = rateLimiter;
    }

    public record VerifiedDocument(String code, String kind, String title, Instant issuedAt, String city, int pages, long sizeBytes,
            String sha256) {}

    @PublicEndpoint("public by design; shows no personal details (ADR 0014)")
    @GetMapping("/{code}")
    public ResponseEntity<VerifiedDocument> verify(@PathVariable String code, HttpServletRequest request) {
        rateLimiter.check("verify:" + request.getRemoteAddr(), PER_IP_PER_MINUTE, Duration.ofMinutes(1));
        IssuedDocuments.Issued d = IssuedDocuments.normalize(code).flatMap(documents::find).orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "Unknown code", "Rentora hasn't issued a document with this code. Check it against the PDF."));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new VerifiedDocument(
                d.code(), d.kind().label(), d.title(), d.issuedAt(), d.city(), d.pages(), d.sizeBytes(), d.sha256()));
    }
}
