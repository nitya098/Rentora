package com.rentora.tenancy.invite;

import com.rentora.common.web.CurrentUser;
import com.rentora.common.web.PublicEndpoint;
import com.rentora.tenancy.TenancyRequests.InviteRequest;
import com.rentora.tenancy.TenancyViews.AcceptedInvite;
import com.rentora.tenancy.TenancyViews.CreatedInvite;
import com.rentora.tenancy.TenancyViews.InvitePreview;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class InviteController {

    private final InviteService service;

    public InviteController(InviteService service) {
        this.service = service;
    }

    @PostMapping("/api/v1/tenancies/{tenancyId}/invites")
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedInvite create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @Valid @RequestBody InviteRequest request) {
        return service.create(tenancyId, CurrentUser.id(jwt), request);
    }

    @DeleteMapping("/api/v1/tenancies/{tenancyId}/invites/{inviteId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID inviteId) {
        service.revoke(tenancyId, CurrentUser.id(jwt), inviteId);
    }

    /** Public: lets the invitee see what they're joining before logging in. */
    @PublicEndpoint("the 256-bit token in the URL is the credential")
    @GetMapping("/api/v1/invites/{token}")
    public InvitePreview preview(@PathVariable String token) {
        return service.preview(token);
    }

    @PostMapping("/api/v1/invites/{token}/accept")
    public AcceptedInvite accept(@AuthenticationPrincipal Jwt jwt, @PathVariable String token) {
        return service.accept(token, CurrentUser.id(jwt));
    }
}
