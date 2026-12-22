package com.rentora.settlement;

import com.rentora.common.web.ApiException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/** The deposit settlement of one tenancy. See {@link SettlementStatus} for the lifecycle. */
@Entity
@Table(name = "settlements")
public class Settlement {

    @Id
    private UUID id;

    @Column(name = "tenancy_id", nullable = false)
    private UUID tenancyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SettlementStatus status;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "proposed_at")
    private Instant proposedAt;

    @Column(name = "response_due_at")
    private Instant responseDueAt;

    @Column(name = "agreed_at")
    private Instant agreedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "agreement_basis", length = 20)
    private AgreementBasis agreementBasis;

    @Column(name = "deposit_paise")
    private Long depositPaise;

    @Column(name = "owed_before_paise")
    private Long owedBeforePaise;

    @Column(name = "deductions_paise")
    private Long deductionsPaise;

    @Column(name = "net_paise")
    private Long netPaise;

    @Column(name = "record_hash", length = 64)
    private String recordHash;

    @Column(name = "settled_at")
    private Instant settledAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "lock_version", nullable = false)
    private Long lockVersion;

    public enum AgreementBasis {
        /** Every deduction accepted by the tenants or withdrawn by the landlord. */
        ALL_ACCEPTED,
        /** The tenants didn't answer some deductions before the deadline; those were deemed accepted. */
        DEADLINE_PASSED
    }

    /** The amounts frozen at agreement. {@code net} positive: landlord refunds; negative: tenants owe. */
    public record Totals(long deposit, long owedBefore, long deductions, long net) {}

    protected Settlement() {
        // for JPA
    }

    Settlement(UUID tenancyId, UUID landlordId, Instant now) {
        this.id = UUID.randomUUID();
        this.tenancyId = tenancyId;
        this.status = SettlementStatus.DRAFT;
        this.createdBy = landlordId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    void propose(Instant now, Instant responseDue) {
        require(SettlementStatus.DRAFT, "Only a draft can be sent to the tenants.");
        status = SettlementStatus.PROPOSED;
        proposedAt = now;
        responseDueAt = responseDue;
        updatedAt = now;
    }

    void agree(AgreementBasis basis, Totals totals, String hash, Instant now) {
        require(SettlementStatus.PROPOSED, "Only a proposed settlement can be agreed.");
        status = SettlementStatus.AGREED;
        agreementBasis = basis;
        agreedAt = now;
        depositPaise = totals.deposit();
        owedBeforePaise = totals.owedBefore();
        deductionsPaise = totals.deductions();
        netPaise = totals.net();
        recordHash = hash;
        updatedAt = now;
    }

    void refundSent(Instant now) {
        require(SettlementStatus.AGREED, "A refund can be recorded once the settlement is agreed.");
        status = SettlementStatus.REFUND_SENT;
        updatedAt = now;
    }

    void refundNotReceived(Instant now) {
        require(SettlementStatus.REFUND_SENT, "There's no refund waiting for confirmation.");
        status = SettlementStatus.AGREED;
        updatedAt = now;
    }

    void settle(Instant now) {
        if (status != SettlementStatus.AGREED && status != SettlementStatus.REFUND_SENT) {
            throw new IllegalStateException("Settlement " + id + " is " + status);
        }
        status = SettlementStatus.SETTLED;
        settledAt = now;
        updatedAt = now;
    }

    void touch(Instant now) {
        updatedAt = now;
    }

    void require(SettlementStatus expected, String message) {
        if (status != expected) {
            throw new ApiException(HttpStatus.CONFLICT, "Can't do that now", message);
        }
    }

    public boolean responseDeadlinePassed(Instant now) {
        return responseDueAt != null && !now.isBefore(responseDueAt);
    }

    public Totals frozenTotals() {
        return agreedAt == null ? null : new Totals(depositPaise, owedBeforePaise, deductionsPaise, netPaise);
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenancyId() {
        return tenancyId;
    }

    public SettlementStatus getStatus() {
        return status;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getProposedAt() {
        return proposedAt;
    }

    public Instant getResponseDueAt() {
        return responseDueAt;
    }

    public Instant getAgreedAt() {
        return agreedAt;
    }

    public AgreementBasis getAgreementBasis() {
        return agreementBasis;
    }

    public String getRecordHash() {
        return recordHash;
    }

    public Instant getSettledAt() {
        return settledAt;
    }
}
