package com.rentora.repair;

import com.rentora.storage.PhotoUploads;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** A photo on a repair ticket, fingerprinted and timestamped by the server. Kept as evidence. */
@Entity
@Immutable
@Table(name = "repair_photos")
public class RepairPhoto {

    @Id
    private UUID id;

    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;

    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "uploaded_by", nullable = false)
    private UUID uploadedBy;

    @Column(name = "storage_key", nullable = false, length = 200)
    private String storageKey;

    @Column(name = "content_type", nullable = false, length = 50)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(nullable = false, length = 64)
    private String sha256;

    private Integer width;

    private Integer height;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    protected RepairPhoto() {
        // for JPA
    }

    RepairPhoto(UUID ticketId, UUID eventId, UUID uploadedBy, PhotoUploads.Stored stored, Instant now) {
        this.id = stored.id();
        this.ticketId = ticketId;
        this.eventId = eventId;
        this.uploadedBy = uploadedBy;
        this.storageKey = stored.key();
        this.contentType = stored.contentType();
        this.sizeBytes = stored.sizeBytes();
        this.sha256 = stored.sha256();
        this.width = stored.width();
        this.height = stored.height();
        this.receivedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public UUID getEventId() {
        return eventId;
    }

    public UUID getUploadedBy() {
        return uploadedBy;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }
}
