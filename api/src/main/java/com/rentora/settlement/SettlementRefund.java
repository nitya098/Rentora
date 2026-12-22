package com.rentora.settlement;

import com.rentora.rent.PaymentMethod;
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

/** A refund the landlord says they paid. Counts only after a tenant confirms it. */
@Entity
@Table(name = "settlement_refunds")
public class SettlementRefund {

    @Id
    private UUID id;

    @Column(name = "settlement_id", nullable = false)
    private UUID settlementId;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethod method;

    @Column(name = "paid_on", nullable = false)
    private LocalDate paidOn;

    @Column(length = 100)
    private String reference;

    @Column(name = "recorded_by", nullable = false)
    private UUID recordedBy;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RefundStatus status;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_reason", length = 300)
    private String decisionReason;

    @Version
    @Column(name = "lock_version", nullable = false)
    private Long lockVersion;

    protected SettlementRefund() {
        // for JPA
    }

    SettlementRefund(UUID settlementId, long amountPaise, PaymentMethod method, LocalDate paidOn, String reference,
            UUID recordedBy, Instant now) {
        this.id = UUID.randomUUID();
        this.settlementId = settlementId;
        this.amountPaise = amountPaise;
        this.method = method;
        this.paidOn = paidOn;
        this.reference = reference;
        this.recordedBy = recordedBy;
        this.recordedAt = now;
        this.status = RefundStatus.SENT;
    }

    void decide(RefundStatus outcome, UUID tenantId, String reason, Instant now) {
        this.status = outcome;
        this.decidedBy = tenantId;
        this.decidedAt = now;
        this.decisionReason = reason;
    }

    public UUID getId() {
        return id;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public LocalDate getPaidOn() {
        return paidOn;
    }

    public String getReference() {
        return reference;
    }

    public UUID getRecordedBy() {
        return recordedBy;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public RefundStatus getStatus() {
        return status;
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
