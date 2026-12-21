package com.rentora.inspection;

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

/** One reviewer's verdict on one item: accept it as recorded, or dispute it with a reason. */
@Entity
@Table(name = "inspection_item_reviews")
public class ItemReview {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    private InspectionItem item;

    @Column(name = "reviewer_id", nullable = false)
    private UUID reviewerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReviewDecision decision;

    @Column(length = 1000)
    private String comment;

    @Column(name = "decided_at", nullable = false)
    private Instant decidedAt;

    protected ItemReview() {
        // for JPA
    }

    ItemReview(InspectionItem item, UUID reviewerId, ReviewDecision decision, String comment, Instant now) {
        this.item = item;
        this.reviewerId = reviewerId;
        update(decision, comment, now);
    }

    void update(ReviewDecision decision, String comment, Instant now) {
        this.decision = decision;
        this.comment = comment;
        this.decidedAt = now;
    }

    public UUID getReviewerId() {
        return reviewerId;
    }

    public ReviewDecision getDecision() {
        return decision;
    }

    public String getComment() {
        return comment;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
