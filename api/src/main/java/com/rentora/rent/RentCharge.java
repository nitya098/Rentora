package com.rentora.rent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Something tenants owe. Created by {@link ChargeService} with plain SQL; append-only in the database. */
@Entity
@Immutable
@Table(name = "rent_charges")
public class RentCharge {

    @Id
    private UUID id;

    @Column(name = "tenancy_id", nullable = false)
    private UUID tenancyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ChargeKind kind;

    @Column(length = 7)
    private String period;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Column(nullable = false, length = 80)
    private String label;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RentCharge() {
        // for JPA
    }

    /** A month's rent with its adjustments folded in. Never persisted. */
    RentCharge mergedWith(long netAmountPaise, String currentLabel) {
        RentCharge merged = new RentCharge();
        merged.id = id;
        merged.tenancyId = tenancyId;
        merged.kind = kind;
        merged.period = period;
        merged.dueDate = dueDate;
        merged.amountPaise = netAmountPaise;
        merged.label = currentLabel;
        merged.createdAt = createdAt;
        return merged;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenancyId() {
        return tenancyId;
    }

    public ChargeKind getKind() {
        return kind;
    }

    public String getPeriod() {
        return period;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public String getLabel() {
        return label;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
