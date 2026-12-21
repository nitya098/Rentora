package com.rentora.tenancy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tenancy_members")
public class TenancyMember {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenancy_id", nullable = false)
    private Tenancy tenancy;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TenancyRole role;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Column(name = "confirmed_version")
    private Integer confirmedVersion;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    protected TenancyMember() {
        // for JPA
    }

    TenancyMember(Tenancy tenancy, UUID userId, TenancyRole role, Instant now) {
        this.tenancy = tenancy;
        this.userId = userId;
        this.role = role;
        this.joinedAt = now;
    }

    void confirm(int version, Instant now) {
        this.confirmedVersion = version;
        this.confirmedAt = now;
    }

    void clearConfirmation() {
        this.confirmedVersion = null;
        this.confirmedAt = null;
    }

    public boolean hasConfirmed(int version) {
        return confirmedVersion != null && confirmedVersion == version;
    }

    public UUID getUserId() {
        return userId;
    }

    public TenancyRole getRole() {
        return role;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }
}
