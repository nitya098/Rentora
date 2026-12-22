package com.rentora.repair;

import com.rentora.common.web.ApiException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/** A repair request. Status changes are the methods below (see {@link RepairStatus}). */
@Entity
@Table(name = "repair_tickets")
public class RepairTicket {

    @Id
    private UUID id;

    @Column(name = "tenancy_id", nullable = false)
    private UUID tenancyId;

    @Column(nullable = false)
    private int number;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 2000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RepairCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RepairUrgency urgency;

    @Column(name = "room_name", length = 60)
    private String roomName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RepairStatus status;

    @Column(name = "raised_by", nullable = false)
    private UUID raisedBy;

    @Column(name = "raised_at", nullable = false)
    private Instant raisedAt;

    @Column(name = "response_due_at", nullable = false)
    private Instant responseDueAt;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "cost_paise")
    private Long costPaise;

    @Enumerated(EnumType.STRING)
    @Column(name = "cost_borne_by", length = 10)
    private CostBorneBy costBorneBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "overdue_notified_at")
    private Instant overdueNotifiedAt;

    @Version
    @Column(name = "lock_version", nullable = false)
    private Long lockVersion;

    protected RepairTicket() {
        // for JPA
    }

    RepairTicket(UUID tenancyId, int number, String title, String description, RepairCategory category,
            RepairUrgency urgency, String roomName, UUID raisedBy, Instant now) {
        this.id = UUID.randomUUID();
        this.tenancyId = tenancyId;
        this.number = number;
        this.title = title;
        this.description = description;
        this.category = category;
        this.urgency = urgency;
        this.roomName = roomName;
        this.status = RepairStatus.OPEN;
        this.raisedBy = raisedBy;
        this.raisedAt = now;
        this.responseDueAt = now.plus(urgency.responseTime());
        this.updatedAt = now;
    }

    // ---- landlord ----

    void acknowledge(Instant now) {
        require(EnumSet.of(RepairStatus.OPEN), "Only a new ticket can be acknowledged.");
        status = RepairStatus.ACKNOWLEDGED;
        acknowledgedAt = now;
        updatedAt = now;
    }

    void start(Instant now) {
        require(EnumSet.of(RepairStatus.OPEN, RepairStatus.ACKNOWLEDGED), "Work can only start on an open ticket.");
        if (acknowledgedAt == null) {
            acknowledgedAt = now;
        }
        status = RepairStatus.IN_PROGRESS;
        updatedAt = now;
    }

    void resolve(Long costPaise, CostBorneBy borneBy, Instant now) {
        require(EnumSet.of(RepairStatus.OPEN, RepairStatus.ACKNOWLEDGED, RepairStatus.IN_PROGRESS),
                "Only an open ticket can be marked fixed.");
        if (acknowledgedAt == null) {
            acknowledgedAt = now;
        }
        status = RepairStatus.RESOLVED;
        resolvedAt = now;
        this.costPaise = costPaise;
        this.costBorneBy = costPaise == null ? null : borneBy;
        updatedAt = now;
    }

    // ---- tenants ----

    void close(Instant now) {
        require(EnumSet.of(RepairStatus.RESOLVED), "Only a ticket marked fixed can be closed.");
        status = RepairStatus.CLOSED;
        closedAt = now;
        updatedAt = now;
    }

    /** Not fixed after all: back to the landlord, with a fresh response deadline. */
    void reopen(Instant now) {
        require(EnumSet.of(RepairStatus.RESOLVED), "Only a ticket marked fixed can be reopened.");
        status = RepairStatus.OPEN;
        acknowledgedAt = null;
        resolvedAt = null;
        responseDueAt = now.plus(urgency.responseTime());
        overdueNotifiedAt = null;
        updatedAt = now;
    }

    void cancel(Instant now) {
        require(EnumSet.of(RepairStatus.OPEN, RepairStatus.ACKNOWLEDGED), "A ticket can only be cancelled before work starts.");
        status = RepairStatus.CANCELLED;
        closedAt = now;
        updatedAt = now;
    }

    void touch(Instant now) {
        updatedAt = now;
    }

    void markOverdueNotified(Instant now) {
        overdueNotifiedAt = now;
    }

    public boolean isOverdue(Instant now) {
        return status == RepairStatus.OPEN && now.isAfter(responseDueAt);
    }

    private void require(Set<RepairStatus> allowed, String message) {
        if (!allowed.contains(status)) {
            throw new ApiException(HttpStatus.CONFLICT, "Can't do that now", message);
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenancyId() {
        return tenancyId;
    }

    public int getNumber() {
        return number;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public RepairCategory getCategory() {
        return category;
    }

    public RepairUrgency getUrgency() {
        return urgency;
    }

    public String getRoomName() {
        return roomName;
    }

    public RepairStatus getStatus() {
        return status;
    }

    public UUID getRaisedBy() {
        return raisedBy;
    }

    public Instant getRaisedAt() {
        return raisedAt;
    }

    public Instant getResponseDueAt() {
        return responseDueAt;
    }

    public Instant getAcknowledgedAt() {
        return acknowledgedAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public Long getCostPaise() {
        return costPaise;
    }

    public CostBorneBy getCostBorneBy() {
        return costBorneBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getOverdueNotifiedAt() {
        return overdueNotifiedAt;
    }
}
