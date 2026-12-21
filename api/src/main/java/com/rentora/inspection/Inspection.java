package com.rentora.inspection;

import com.rentora.common.web.ApiException;
import com.rentora.tenancy.TenancyRole;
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
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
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

    @Column(name = "review_deadline")
    private Instant reviewDeadline;

    @Column(name = "locked_at")
    private Instant lockedAt;

    @Column(name = "record_hash", length = 64)
    private String recordHash;

    @Version
    @Column(name = "lock_version", nullable = false)
    private long lockVersion;

    @OneToMany(mappedBy = "inspection", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("signedAt ASC")
    private List<Signoff> signoffs = new ArrayList<>();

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
    public void complete(UUID userId, TenancyRole role, Instant now, Duration reviewPeriod) {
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
        reviewDeadline = now.plus(reviewPeriod);
        // Completing is the completer's signature: they recorded or approved every entry.
        signoffs.add(new Signoff(this, userId, role, SignoffOutcome.SIGNED, now));
    }

    /** Back to recording. Any reviews and signatures are discarded, because the record may now change. */
    public void reopen(Instant now) {
        if (status != InspectionStatus.COMPLETED) {
            throw new ApiException(HttpStatus.CONFLICT, "Can't reopen",
                    status == InspectionStatus.LOCKED
                            ? "This inspection is locked. Add an amendment instead."
                            : "Only a completed inspection can be reopened.");
        }
        status = InspectionStatus.IN_PROGRESS;
        completedBy = null;
        completedAt = null;
        reviewDeadline = null;
        signoffs.clear();
        items.forEach(InspectionItem::clearReviews);
        updatedAt = now;
    }

    // ---- review and sign-off ----

    /** Reviewers are the members who didn't complete the inspection. */
    public boolean isReviewer(UUID userId) {
        return status == InspectionStatus.COMPLETED && !userId.equals(completedBy) && !hasSigned(userId);
    }

    public void requireReviewer(UUID userId) {
        requireInReview();
        if (userId.equals(completedBy)) {
            throw new ApiException(HttpStatus.CONFLICT, "You completed this inspection",
                    "You completed this inspection, so you've already signed it. The other side reviews it now.");
        }
        if (hasSigned(userId)) {
            throw new ApiException(HttpStatus.CONFLICT, "Already signed", "You've already signed this inspection.");
        }
    }

    public long itemsAwaitingReviewBy(UUID userId) {
        return items.stream().filter(i -> i.reviewBy(userId).isEmpty()).count();
    }

    /** A reviewer signs once they've accepted or disputed every item. Disputes stay on the record. */
    public void sign(UUID userId, TenancyRole role, Instant now) {
        requireReviewer(userId);
        long pending = itemsAwaitingReviewBy(userId);
        if (pending > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Review incomplete",
                    pending + (pending == 1 ? " item still needs" : " items still need") + " your accept or dispute.");
        }
        signoffs.add(new Signoff(this, userId, role, SignoffOutcome.SIGNED, now));
        updatedAt = now;
    }

    public boolean hasSigned(UUID userId) {
        return signoffs.stream().anyMatch(s -> s.getUserId().equals(userId));
    }

    public boolean everyoneSigned(Collection<UUID> memberIds) {
        return memberIds.stream().allMatch(this::hasSigned);
    }

    public boolean reviewDeadlinePassed(Instant now) {
        return reviewDeadline != null && !now.isBefore(reviewDeadline);
    }

    /**
     * Seals the record. Members who never signed are recorded as NO_RESPONSE, never as agreeing. After
     * this the database rejects any change to the inspection or anything in it.
     */
    public void lock(Map<UUID, TenancyRole> members, String recordHash, Instant now) {
        requireInReview();
        members.forEach((userId, role) -> {
            if (!hasSigned(userId)) {
                signoffs.add(new Signoff(this, userId, role, SignoffOutcome.NO_RESPONSE, now));
            }
        });
        this.status = InspectionStatus.LOCKED;
        this.lockedAt = now;
        this.recordHash = recordHash;
        this.updatedAt = now;
    }

    public void requireInProgress() {
        if (status != InspectionStatus.IN_PROGRESS) {
            throw new ApiException(HttpStatus.CONFLICT, "Inspection completed",
                    status == InspectionStatus.LOCKED
                            ? "This inspection is locked. Add an amendment instead."
                            : "This inspection is marked complete. Reopen it to make changes.");
        }
    }

    public void requireInReview() {
        if (status != InspectionStatus.COMPLETED) {
            throw new ApiException(HttpStatus.CONFLICT, "Not in review",
                    status == InspectionStatus.LOCKED ? "This inspection is already locked." : "This inspection hasn't been completed yet.");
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

    public List<Signoff> getSignoffs() {
        return signoffs;
    }

    public Instant getReviewDeadline() {
        return reviewDeadline;
    }

    public Instant getLockedAt() {
        return lockedAt;
    }

    public String getRecordHash() {
        return recordHash;
    }
}
