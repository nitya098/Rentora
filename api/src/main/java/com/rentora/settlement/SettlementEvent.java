package com.rentora.settlement;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** One step in a settlement's history (append-only). A null actor means the system. */
@Entity
@Immutable
@Table(name = "settlement_events")
public class SettlementEvent {

    @Id
    private UUID id;

    @Column(name = "settlement_id", nullable = false)
    private UUID settlementId;

    @Column(name = "actor_id")
    private UUID actorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SettlementEventKind kind;

    @Column(length = 1000)
    private String message;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SettlementEvent() {
        // for JPA
    }

    SettlementEvent(UUID settlementId, UUID actorId, SettlementEventKind kind, String message, Instant now) {
        this.id = UUID.randomUUID();
        this.settlementId = settlementId;
        this.actorId = actorId;
        this.kind = kind;
        this.message = message;
        this.createdAt = now;
    }

    public UUID getActorId() {
        return actorId;
    }

    public SettlementEventKind getKind() {
        return kind;
    }

    public String getMessage() {
        return message;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
