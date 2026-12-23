package com.rentora.tenancy;

import com.rentora.common.web.CurrentUser;
import com.rentora.tenancy.TenancyRequests.ConfirmRequest;
import com.rentora.tenancy.TenancyRequests.CreateTenancyRequest;
import com.rentora.tenancy.TenancyRequests.PropertyRequest;
import com.rentora.tenancy.TenancyRequests.TermsRequest;
import com.rentora.tenancy.TenancyViews.ActivityView;
import com.rentora.tenancy.TenancyViews.TenancyDetail;
import com.rentora.tenancy.TenancyViews.TenancySummary;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tenancies")
public class TenancyController {

    private final TenancyService service;

    public TenancyController(TenancyService service) {
        this.service = service;
    }

    @GetMapping
    public List<TenancySummary> list(@AuthenticationPrincipal Jwt jwt) {
        return service.list(CurrentUser.id(jwt));
    }

    @PostMapping
    @ApiResponse(responseCode = "201", description = "Created; Location points at the tenancy")
    public ResponseEntity<TenancyDetail> create(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateTenancyRequest request) {
        TenancyDetail created = service.create(CurrentUser.id(jwt), request);
        return ResponseEntity.created(URI.create("/api/v1/tenancies/" + created.id())).body(created);
    }

    @GetMapping("/{id}")
    public TenancyDetail get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.get(id, CurrentUser.id(jwt));
    }

    @PutMapping("/{id}/terms")
    public TenancyDetail updateTerms(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody TermsRequest request) {
        return service.updateTerms(id, CurrentUser.id(jwt), request);
    }

    @PutMapping("/{id}/property")
    public TenancyDetail updateProperty(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody PropertyRequest request) {
        return service.updateProperty(id, CurrentUser.id(jwt), request);
    }

    @PostMapping("/{id}/confirm")
    public TenancyDetail confirm(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody ConfirmRequest request) {
        return service.confirm(id, CurrentUser.id(jwt), request.termsVersion());
    }

    @PostMapping("/{id}/cancel")
    public TenancyDetail cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.cancel(id, CurrentUser.id(jwt));
    }

    @GetMapping("/{id}/activity")
    public List<ActivityView> activity(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.activity(id, CurrentUser.id(jwt));
    }
}
