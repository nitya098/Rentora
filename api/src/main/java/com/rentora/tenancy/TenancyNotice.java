package com.rentora.tenancy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Notice to vacate, given by either side. While in force, its move-out date ends the tenancy (and rent)
 * early. Withdrawing keeps the row, so the history stays visible.
 */
@Entity
@Table(name = "tenancy_notices")
public class TenancyNotice {

    @Id
    private UUID id;

    @Column(name = "tenancy_id", nullable = false)
    private UUID tenancyId;

    @Column(name = "given_by", nullable = false)
    private UUID givenBy;

    @Column(name = "given_at", nullable = false)
    private Instant givenAt;

    @Column(name = "move_out_date", nullable = false)
    private LocalDate moveOutDate;

    @Column(length = 500)
    private String note;

    @Column(name = "withdrawn_by")
    private UUID withdrawnBy;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Version
    @Column(name = "lock_version", nullable = false)
    private Long lockVersion;

    protected TenancyNotice() {
        // for JPA
    }

    public TenancyNotice(UUID tenancyId, UUID givenBy, LocalDate moveOutDate, String note, Instant now) {
        this.id = UUID.randomUUID();
        this.tenancyId = tenancyId;
        this.givenBy = givenBy;
        this.givenAt = now;
        this.moveOutDate = moveOutDate;
        this.note = note;
    }

    public void withdraw(UUID userId, Instant now) {
        this.withdrawnBy = userId;
        this.withdrawnAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenancyId() {
        return tenancyId;
    }

    public UUID getGivenBy() {
        return givenBy;
    }

    public Instant getGivenAt() {
        return givenAt;
    }

    public LocalDate getMoveOutDate() {
        return moveOutDate;
    }

    public String getNote() {
        return note;
    }

    public Instant getWithdrawnAt() {
        return withdrawnAt;
    }
}
