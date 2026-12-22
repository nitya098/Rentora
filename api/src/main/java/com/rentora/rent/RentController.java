package com.rentora.rent;

import com.rentora.common.web.CurrentUser;
import com.rentora.rent.RentViews.CheckoutResult;
import com.rentora.rent.RentViews.CheckoutView;
import com.rentora.rent.RentViews.DecisionRequest;
import com.rentora.rent.RentViews.OfflinePaymentRequest;
import com.rentora.rent.RentViews.OrderRequest;
import com.rentora.rent.RentViews.RentOverview;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rent for one tenancy. Every change returns the fresh overview, so the page never shows a stale
 * balance after acting.
 */
@RestController
@RequestMapping("/api/v1/tenancies/{tenancyId}/rent")
public class RentController {

    /** Response header with the verification code printed on a downloaded PDF (see /verify). */
    public static final String DOCUMENT_CODE = "X-Rentora-Document-Code";

    private final RentService rent;
    private final PaymentService payments;
    private final ReceiptService receipts;

    public RentController(RentService rent, PaymentService payments, ReceiptService receipts) {
        this.rent = rent;
        this.payments = payments;
        this.receipts = receipts;
    }

    @GetMapping
    public RentOverview overview(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId) {
        return rent.overview(tenancyId, CurrentUser.id(jwt));
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public CheckoutView createOrder(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @Valid @RequestBody OrderRequest request) {
        return payments.createOrder(tenancyId, CurrentUser.id(jwt), request.amountPaise());
    }

    @PostMapping("/payments/{paymentId}/checkout")
    public RentOverview completeCheckout(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID paymentId, @Valid @RequestBody CheckoutResult result) {
        UUID userId = CurrentUser.id(jwt);
        payments.completeCheckout(tenancyId, paymentId, userId, result);
        return rent.overview(tenancyId, userId);
    }

    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public RentOverview recordOffline(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @Valid @RequestBody OfflinePaymentRequest request) {
        UUID userId = CurrentUser.id(jwt);
        payments.recordOffline(tenancyId, userId, request);
        return rent.overview(tenancyId, userId);
    }

    @PostMapping("/payments/{paymentId}/confirm")
    public RentOverview confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID paymentId) {
        UUID userId = CurrentUser.id(jwt);
        payments.confirm(tenancyId, paymentId, userId);
        return rent.overview(tenancyId, userId);
    }

    @PostMapping("/payments/{paymentId}/reject")
    public RentOverview reject(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId, @PathVariable UUID paymentId,
            @Valid @RequestBody DecisionRequest request) {
        UUID userId = CurrentUser.id(jwt);
        payments.reject(tenancyId, paymentId, userId, request.reason());
        return rent.overview(tenancyId, userId);
    }

    @PostMapping("/payments/{paymentId}/void")
    public RentOverview voidPayment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID paymentId, @Valid @RequestBody DecisionRequest request) {
        UUID userId = CurrentUser.id(jwt);
        payments.voidPayment(tenancyId, paymentId, userId, request.reason());
        return rent.overview(tenancyId, userId);
    }

    @GetMapping(path = "/payments/{paymentId}/receipt.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> receipt(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID tenancyId,
            @PathVariable UUID paymentId) {
        ReceiptService.ReceiptPdf pdf = receipts.render(tenancyId, paymentId, CurrentUser.id(jwt));
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(pdf.filename()).build().toString())
                .cacheControl(CacheControl.noStore())
                .header(DOCUMENT_CODE, pdf.code())
                .body(pdf.bytes());
    }
}
