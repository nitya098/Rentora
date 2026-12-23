package com.rentora.agreement;

import com.rentora.agreement.AgreementViews.AgreementView;
import com.rentora.agreement.AgreementViews.QuestionRequest;
import com.rentora.agreement.AgreementViews.QuestionView;
import com.rentora.agreement.AgreementViews.TextRequest;
import com.rentora.common.web.CurrentUser;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/tenancies/{tenancyId}/agreement")
public class AgreementController {

    private final AgreementService agreements;

    public AgreementController(AgreementService agreements) {
        this.agreements = agreements;
    }

    @GetMapping
    public AgreementView view(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        return agreements.view(tenancyId, CurrentUser.id(jwt));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AgreementView upload(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @RequestPart("file") MultipartFile file) {
        return agreements.uploadPdf(tenancyId, CurrentUser.id(jwt), file);
    }

    @PostMapping(path = "/text", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AgreementView paste(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @Valid @RequestBody TextRequest request) {
        return agreements.uploadText(tenancyId, CurrentUser.id(jwt), request);
    }

    @DeleteMapping
    public AgreementView delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        return agreements.delete(tenancyId, CurrentUser.id(jwt));
    }

    @PostMapping("/analysis")
    public AgreementView analyze(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        return agreements.analyze(tenancyId, CurrentUser.id(jwt));
    }

    @PostMapping("/questions")
    @ResponseStatus(HttpStatus.CREATED)
    public QuestionView ask(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @Valid @RequestBody QuestionRequest request) {
        return agreements.ask(tenancyId, CurrentUser.id(jwt), request.question());
    }

    @GetMapping(path = "/file", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> file(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        AgreementService.File file = agreements.file(tenancyId, CurrentUser.id(jwt));
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.fileName(),
                        StandardCharsets.UTF_8).build().toString())
                .cacheControl(CacheControl.noStore())
                .body(file.bytes());
    }
}
