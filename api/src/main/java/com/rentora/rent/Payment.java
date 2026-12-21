package com.rentora.rent;

import com.rentora.common.web.ApiException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/** A payment towards a tenancy, online or offline. State changes are the methods below (see {@link PaymentStatus}). */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    private UUID id;

    @Column(name = "tenancy_id", nullable = false)
    private UUID tenancyId;

    @Column(name = "payer_id", nullable = false)
    private UUID payerId;

    @Column(name = "recorded_by", nullable = false)
    private UUID recordedBy;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethod method;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PaymentStatus status;

    @Column(name = "paid_on")
    private LocalDate paidOn;

    @Column(length = 100)
    private String reference;

    @Column(length = 500)
    private String note;

    @Column(name = "gateway_order_id", length = 64)
    private String gatewayOrderId;

    @Column(name = "gateway_payment_id", length = 64)
    private String gatewayPaymentId;

    @Column(name = "failure_reason", length = 300)
    private String failureReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "settled_at")
    private Instant settledAt;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_reason", length = 300)
    private String decisionReason;

    @Version
    @Column(name = "lock_version", nullable = false)
    private Long lockVersion;

    protected Payment() {
        // for JPA
    }

    private Payment(UUID tenancyId, UUID payerId, UUID recordedBy, long amountPaise, PaymentMethod method,
            PaymentStatus status, Instant now) {
        this.id = UUID.randomUUID();
        this.tenancyId = tenancyId;
        this.payerId = payerId;
        this.recordedBy = recordedBy;
        this.amountPaise = amountPaise;
        this.method = method;
        this.status = status;
        this.createdAt = now;
    }

    static Payment online(UUID tenancyId, UUID payerId, long amountPaise, Instant now) {
        return new Payment(tenancyId, payerId, payerId, amountPaise, PaymentMethod.ONLINE, PaymentStatus.CREATED, now);
    }

    /** Recorded by the landlord (confirmed at once) or reported by a tenant (waits for the landlord). */
    static Payment offline(UUID tenancyId, UUID payerId, UUID recordedBy, boolean byLandlord, long amountPaise,
            PaymentMethod method, LocalDate paidOn, String reference, String note, Instant now) {
        if (method == PaymentMethod.ONLINE) {
            throw new IllegalArgumentException("Offline payments can't use the ONLINE method");
        }
        Payment payment = new Payment(tenancyId, payerId, recordedBy, amountPaise, method,
                byLandlord ? PaymentStatus.CONFIRMED : PaymentStatus.PENDING_CONFIRMATION, now);
        payment.paidOn = paidOn;
        payment.reference = reference;
        payment.note = note;
        if (byLandlord) {
            payment.settledAt = now;
            payment.decidedBy = recordedBy;
            payment.decidedAt = now;
        }
        return payment;
    }

    void attachOrder(String orderId) {
        this.gatewayOrderId = orderId;
    }

    /** Returns true if this call settled the payment (false if it was already captured). */
    boolean capture(String gatewayPaymentId, LocalDate paidOn, Instant now) {
        if (status == PaymentStatus.CAPTURED) {
            if (this.gatewayPaymentId == null) {
                this.gatewayPaymentId = gatewayPaymentId;
            }
            return false;
        }
        if (status != PaymentStatus.CREATED && status != PaymentStatus.FAILED) {
            throw new IllegalStateException("Payment " + id + " is " + status);
        }
        this.status = PaymentStatus.CAPTURED;
        this.gatewayPaymentId = gatewayPaymentId;
        this.paidOn = paidOn;
        this.settledAt = now;
        this.failureReason = null;
        return true;
    }

    /** Only an open order can fail; a late failure report never undoes a capture. */
    boolean fail(String reason) {
        if (status != PaymentStatus.CREATED) {
            return false;
        }
        this.status = PaymentStatus.FAILED;
        this.failureReason = reason == null || reason.isBlank() ? "Payment failed" : truncate(reason, 300);
        return true;
    }

    void confirm(UUID landlordId, Instant now) {
        requireStatus(PaymentStatus.PENDING_CONFIRMATION, "Only payments waiting for confirmation can be confirmed.");
        this.status = PaymentStatus.CONFIRMED;
        this.settledAt = now;
        decide(landlordId, null, now);
    }

    void reject(UUID landlordId, String reason, Instant now) {
        requireStatus(PaymentStatus.PENDING_CONFIRMATION, "Only payments waiting for confirmation can be rejected.");
        this.status = PaymentStatus.REJECTED;
        decide(landlordId, reason, now);
    }

    void voidPayment(UUID landlordId, String reason, Instant now) {
        requireStatus(PaymentStatus.CONFIRMED, "Only confirmed offline payments can be voided.");
        this.status = PaymentStatus.VOIDED;
        decide(landlordId, reason, now);
    }

    private void decide(UUID landlordId, String reason, Instant now) {
        this.decidedBy = landlordId;
        this.decidedAt = now;
        this.decisionReason = reason;
    }

    private void requireStatus(PaymentStatus expected, String message) {
        if (status != expected) {
            throw new ApiException(HttpStatus.CONFLICT, "Payment can't be changed", message);
        }
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenancyId() {
        return tenancyId;
    }

    public UUID getPayerId() {
        return payerId;
    }

    public UUID getRecordedBy() {
        return recordedBy;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public LocalDate getPaidOn() {
        return paidOn;
    }

    public String getReference() {
        return reference;
    }

    public String getNote() {
        return note;
    }

    public String getGatewayOrderId() {
        return gatewayOrderId;
    }

    public String getGatewayPaymentId() {
        return gatewayPaymentId;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getSettledAt() {
        return settledAt;
    }

    public UUID getDecidedBy() {
        return decidedBy;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getDecisionReason() {
        return decisionReason;
    }
}
