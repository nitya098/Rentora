package com.rentora.inspection;

import com.rentora.common.web.ApiException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;

@Entity
@Table(name = "inspections")
public class Inspection {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenancy_id", nullable = false)
    private UUID tenancyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InspectionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InspectionStatus status;

    @Column(name = "started_by", nullable = false)
    private UUID startedBy;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "completed_by")
    private UUID completedBy;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "lock_version", nullable = false)
    private long lockVersion;

    @OneToMany(mappedBy = "inspection", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("roomPosition ASC, position ASC")
    private List<InspectionItem> items = new ArrayList<>();

    protected Inspection() {
        // for JPA
    }

    public Inspection(UUID tenancyId, InspectionType type, UUID startedBy, Instant now) {
        this.tenancyId = tenancyId;
        this.type = type;
        this.status = InspectionStatus.IN_PROGRESS;
        this.startedBy = startedBy;
        this.startedAt = now;
        this.updatedAt = now;
    }

    public InspectionItem addItem(ItemSnapshot snapshot, Instant now) {
        InspectionItem item = new InspectionItem(this, snapshot, now);
        items.add(item);
        return item;
    }

    public Optional<InspectionItem> findItem(UUID itemId) {
        return items.stream().filter(i -> i.getId().equals(itemId)).findFirst();
    }

    public long checkedCount() {
        return items.stream().filter(i -> i.getCondition() != ItemCondition.NOT_CHECKED).count();
    }

    /**
     * Marks the walkthrough finished. Every item needs a condition, and damaged, broken or missing items
     * need a note, so the record is specific enough to settle a dispute later.
     */
    public void complete(UUID userId, Instant now) {
        requireInProgress();
        long unchecked = items.size() - checkedCount();
        if (unchecked > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Inspection incomplete",
                    unchecked + (unchecked == 1 ? " item still needs" : " items still need") + " a condition.");
        }
        long missingNotes = items.stream().filter(InspectionItem::needsNoteButHasNone).count();
        if (missingNotes > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Notes needed",
                    missingNotes + (missingNotes == 1 ? " item marked" : " items marked")
                            + " damaged, not working or missing need a short note.");
        }
        status = InspectionStatus.COMPLETED;
        completedBy = userId;
        completedAt = now;
        updatedAt = now;
    }

    public void reopen(Instant now) {
        if (status != InspectionStatus.COMPLETED) {
            throw new ApiException(HttpStatus.CONFLICT, "Not completed", "Only a completed inspection can be reopened.");
        }
        status = InspectionStatus.IN_PROGRESS;
        completedBy = null;
        completedAt = null;
        updatedAt = now;
    }

    public void requireInProgress() {
        if (status != InspectionStatus.IN_PROGRESS) {
            throw new ApiException(HttpStatus.CONFLICT, "Inspection completed",
                    "This inspection is marked complete. Reopen it to make changes.");
        }
    }

    public void touch(Instant now) {
        updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenancyId() {
        return tenancyId;
    }

    public InspectionType getType() {
        return type;
    }

    public InspectionStatus getStatus() {
        return status;
    }

    public UUID getStartedBy() {
        return startedBy;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public UUID getCompletedBy() {
        return completedBy;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<InspectionItem> getItems() {
        return items;
    }
}
