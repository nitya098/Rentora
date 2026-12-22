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

/**
 * One deduction the landlord wants to keep from the deposit, with optional evidence (a move-out inspection
 * item, a repair ticket). Its amount can only go down once proposed; it freezes when the settlement is agreed.
 */
@Entity
@Table(name = "settlement_claims")
public class SettlementClaim {

    @Id
    private UUID id;

    @Column(name = "settlement_id", nullable = false)
    private UUID settlementId;

    @Column(nullable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ClaimKind kind;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(name = "original_paise", nullable = false)
    private long originalPaise;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Column(name = "inspection_item_id")
    private UUID inspectionItemId;

    @Column(name = "repair_ticket_id")
    private UUID repairTicketId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ClaimStatus status;

    @Column(name = "response_reason", length = 1000)
    private String responseReason;

    @Column(name = "counter_paise")
    private Long counterPaise;

    @Column(name = "responded_by")
    private UUID respondedBy;

    @Column(name = "responded_at")
    private Instant respondedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "lock_version", nullable = false)
    private Long lockVersion;

    protected SettlementClaim() {
        // for JPA
    }

    SettlementClaim(UUID settlementId, int position, ClaimKind kind, String description, long amountPaise,
            UUID inspectionItemId, UUID repairTicketId, Instant now) {
        this.id = UUID.randomUUID();
        this.settlementId = settlementId;
        this.position = position;
        this.status = ClaimStatus.PENDING;
        this.createdAt = now;
        edit(kind, description, amountPaise, inspectionItemId, repairTicketId, now);
    }

    /** Draft only: anything can change. */
    void edit(ClaimKind kind, String description, long amountPaise, UUID inspectionItemId, UUID repairTicketId, Instant now) {
        this.kind = kind;
        this.description = description;
        this.originalPaise = amountPaise;
        this.amountPaise = amountPaise;
        this.inspectionItemId = inspectionItemId;
        this.repairTicketId = repairTicketId;
        this.updatedAt = now;
    }

    void accept(UUID tenantId, Instant now) {
        if (status != ClaimStatus.PENDING && status != ClaimStatus.DISPUTED) {
            throw conflict("This deduction has already been decided.");
        }
        status = ClaimStatus.ACCEPTED;
        respondedBy = tenantId;
        respondedAt = now;
        updatedAt = now;
    }

    void dispute(UUID tenantId, String reason, Long counterPaise, Instant now) {
        if (status != ClaimStatus.PENDING) {
            throw conflict("Only a deduction waiting for your answer can be disputed.");
        }
        if (counterPaise != null && counterPaise >= amountPaise) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Counter-offer too high",
                    "A counter-offer must be less than the amount claimed.");
        }
        status = ClaimStatus.DISPUTED;
        responseReason = reason;
        this.counterPaise = counterPaise;
        respondedBy = tenantId;
        respondedAt = now;
        updatedAt = now;
    }

    /**
     * The landlord lowers the amount. Meeting (or beating) the tenants' counter-offer settles it; otherwise
     * it goes back to the tenants to answer again.
     */
    void revise(long newAmount, Instant now) {
        if (status != ClaimStatus.PENDING && status != ClaimStatus.DISPUTED) {
            throw conflict("Only an undecided or disputed deduction can be revised.");
        }
        if (newAmount <= 0 || newAmount >= amountPaise) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Lower the amount",
                    "A revision must lower the amount; to drop it entirely, withdraw it.");
        }
        boolean meetsCounter = counterPaise != null && newAmount <= counterPaise;
        amountPaise = newAmount;
        status = meetsCounter ? ClaimStatus.ACCEPTED : ClaimStatus.PENDING;
        if (!meetsCounter) {
            responseReason = null;
            counterPaise = null;
            respondedBy = null;
            respondedAt = null;
        }
        updatedAt = now;
    }

    void withdraw(Instant now) {
        if (status.isSettled()) {
            throw conflict("This deduction has already been decided.");
        }
        status = ClaimStatus.WITHDRAWN;
        updatedAt = now;
    }

    void deemAccepted(Instant now) {
        if (status == ClaimStatus.PENDING) {
            status = ClaimStatus.DEEMED_ACCEPTED;
            updatedAt = now;
        }
    }

    private static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, "Can't do that now", message);
    }

    public UUID getId() {
        return id;
    }

    public UUID getSettlementId() {
        return settlementId;
    }

    public int getPosition() {
        return position;
    }

    public ClaimKind getKind() {
        return kind;
    }

    public String getDescription() {
        return description;
    }

    public long getOriginalPaise() {
        return originalPaise;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public UUID getInspectionItemId() {
        return inspectionItemId;
    }

    public UUID getRepairTicketId() {
        return repairTicketId;
    }

    public ClaimStatus getStatus() {
        return status;
    }

    public String getResponseReason() {
        return responseReason;
    }

    public Long getCounterPaise() {
        return counterPaise;
    }

    public UUID getRespondedBy() {
        return respondedBy;
    }

    public Instant getRespondedAt() {
        return respondedAt;
    }
}
