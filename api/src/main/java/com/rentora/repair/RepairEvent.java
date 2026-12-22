package com.rentora.repair;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** One entry in a ticket's history (append-only in the database). A null actor means the system. */
@Entity
@Immutable
@Table(name = "repair_events")
public class RepairEvent {

    @Id
    private UUID id;

    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;

    @Column(name = "actor_id")
    private UUID actorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RepairEventKind kind;

    @Column(length = 2000)
    private String message;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RepairEvent() {
        // for JPA
    }

    RepairEvent(UUID ticketId, UUID actorId, RepairEventKind kind, String message, Instant now) {
        this.id = UUID.randomUUID();
        this.ticketId = ticketId;
        this.actorId = actorId;
        this.kind = kind;
        this.message = message;
        this.createdAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public UUID getActorId() {
        return actorId;
    }

    public RepairEventKind getKind() {
        return kind;
    }

    public String getMessage() {
        return message;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
