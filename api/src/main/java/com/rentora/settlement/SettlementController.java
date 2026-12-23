package com.rentora.settlement;

import com.rentora.common.web.CurrentUser;
import com.rentora.rent.RentController;
import com.rentora.settlement.SettlementViews.ClaimRequest;
import com.rentora.settlement.SettlementViews.NoteRequest;
import com.rentora.settlement.SettlementViews.RefundRequest;
import com.rentora.settlement.SettlementViews.RespondRequest;
import com.rentora.settlement.SettlementViews.ReviseRequest;
import com.rentora.settlement.SettlementViews.SettlementView;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tenancies/{tenancyId}/settlement")
public class SettlementController {

    private final SettlementService settlements;
    private final SettlementReportService reports;

    public SettlementController(SettlementService settlements, SettlementReportService reports) {
        this.settlements = settlements;
        this.reports = reports;
    }

    @GetMapping
    public SettlementView view(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        return settlements.view(tenancyId, CurrentUser.id(jwt));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SettlementView start(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        return settlements.start(tenancyId, CurrentUser.id(jwt));
    }

    @PostMapping("/claims")
    @ResponseStatus(HttpStatus.CREATED)
    public SettlementView addClaim(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @Valid @RequestBody ClaimRequest request) {
        return settlements.addClaim(tenancyId, CurrentUser.id(jwt), request);
    }

    @PutMapping("/claims/{claimId}")
    public SettlementView editClaim(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID claimId,
            @Valid @RequestBody ClaimRequest request) {
        return settlements.editClaim(tenancyId, claimId, CurrentUser.id(jwt), request);
    }

    @DeleteMapping("/claims/{claimId}")
    public SettlementView deleteClaim(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID claimId) {
        return settlements.deleteClaim(tenancyId, claimId, CurrentUser.id(jwt));
    }

    @PostMapping("/propose")
    public SettlementView propose(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        return settlements.propose(tenancyId, CurrentUser.id(jwt));
    }

    @PostMapping("/claims/{claimId}/respond")
    public SettlementView respond(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID claimId,
            @Valid @RequestBody RespondRequest request) {
        return settlements.respond(tenancyId, claimId, CurrentUser.id(jwt), request);
    }

    @PostMapping("/claims/{claimId}/revise")
    public SettlementView revise(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID claimId,
            @Valid @RequestBody ReviseRequest request) {
        return settlements.revise(tenancyId, claimId, CurrentUser.id(jwt), request.amountPaise(), request.note());
    }

    @PostMapping("/claims/{claimId}/withdraw")
    public SettlementView withdraw(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID claimId,
            @Valid @RequestBody NoteRequest request) {
        return settlements.withdraw(tenancyId, claimId, CurrentUser.id(jwt), request.note());
    }

    @PostMapping("/finalize")
    public SettlementView finalizeAfterDeadline(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        return settlements.finalizeAfterDeadline(tenancyId, CurrentUser.id(jwt));
    }

    @PostMapping("/refund")
    public SettlementView recordRefund(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @Valid @RequestBody RefundRequest request) {
        return settlements.recordRefund(tenancyId, CurrentUser.id(jwt), request);
    }

    @PostMapping("/refund/confirm")
    public SettlementView confirmRefund(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        return settlements.confirmRefund(tenancyId, CurrentUser.id(jwt));
    }

    @PostMapping("/refund/not-received")
    public SettlementView refundNotReceived(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @Valid @RequestBody NoteRequest request) {
        return settlements.refundNotReceived(tenancyId, CurrentUser.id(jwt), request.note());
    }

    @GetMapping(path = "/statement.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> statement(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        SettlementReportService.Pdf pdf = reports.render(tenancyId, CurrentUser.id(jwt));
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(pdf.filename()).build().toString())
                .cacheControl(CacheControl.noStore())
                .header(RentController.DOCUMENT_CODE, pdf.code())
                .body(pdf.bytes());
    }
}
