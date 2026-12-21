package com.rentora.inspection;

import com.rentora.tenancy.TenancyRole;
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
@Table(name = "inspection_signoffs")
public class Signoff {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inspection_id", nullable = false)
    private Inspection inspection;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TenancyRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SignoffOutcome outcome;

    @Column(name = "signed_at", nullable = false)
    private Instant signedAt;

    protected Signoff() {
        // for JPA
    }

    Signoff(Inspection inspection, UUID userId, TenancyRole role, SignoffOutcome outcome, Instant at) {
        this.inspection = inspection;
        this.userId = userId;
        this.role = role;
        this.outcome = outcome;
        this.signedAt = at;
    }

    public UUID getUserId() {
        return userId;
    }

    public TenancyRole getRole() {
        return role;
    }

    public SignoffOutcome getOutcome() {
        return outcome;
    }

    public Instant getSignedAt() {
        return signedAt;
    }
}
