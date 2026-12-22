package com.rentora.inspection;

import com.rentora.property.ItemCategory;
import com.rentora.property.RoomType;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Entity
@Table(name = "inspection_items")
public class InspectionItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inspection_id", nullable = false)
    private Inspection inspection;

    @Column(name = "room_name", nullable = false, length = 60)
    private String roomName;

    @Enumerated(EnumType.STRING)
    @Column(name = "room_type", nullable = false, length = 30)
    private RoomType roomType;

    @Column(name = "room_position", nullable = false)
    private int roomPosition;

    @Column(nullable = false, length = 80)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ItemCategory category;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ItemCondition condition;

    @Column(length = 1000)
    private String note;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "item", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("receivedAt ASC")
    private List<InspectionPhoto> photos = new ArrayList<>();

    /** On a move-out inspection: the same item in the locked move-in record. */
    @Column(name = "baseline_item_id")
    private UUID baselineItemId;

    @OneToMany(mappedBy = "item", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("decidedAt ASC")
    private List<ItemReview> reviews = new ArrayList<>();

    void linkBaseline(UUID moveInItemId) {
        this.baselineItemId = moveInItemId;
    }

    public UUID getBaselineItemId() {
        return baselineItemId;
    }

    protected InspectionItem() {
        // for JPA
    }

    InspectionItem(Inspection inspection, ItemSnapshot s, Instant now) {
        this.inspection = inspection;
        this.roomName = s.roomName();
        this.roomType = s.roomType();
        this.roomPosition = s.roomPosition();
        this.name = s.name();
        this.category = s.category();
        this.quantity = s.quantity();
        this.position = s.position();
        this.condition = ItemCondition.NOT_CHECKED;
        this.createdAt = now;
    }

    public void record(ItemCondition condition, String note, UUID userId, Instant now) {
        this.condition = condition;
        this.note = note;
        this.updatedBy = userId;
        this.updatedAt = now;
    }

    public InspectionPhoto addPhoto(InspectionPhoto photo) {
        photos.add(photo);
        return photo;
    }

    public Optional<InspectionPhoto> findPhoto(UUID photoId) {
        return photos.stream().filter(p -> p.getId().equals(photoId)).findFirst();
    }

    public void removePhoto(InspectionPhoto photo) {
        photos.remove(photo);
    }

    /** Records or replaces this reviewer's decision. */
    public void review(UUID reviewerId, ReviewDecision decision, String comment, Instant now) {
        Optional<ItemReview> existing = reviewBy(reviewerId);
        if (existing.isPresent()) {
            existing.get().update(decision, comment, now);
        } else {
            reviews.add(new ItemReview(this, reviewerId, decision, comment, now));
        }
    }

    public Optional<ItemReview> reviewBy(UUID reviewerId) {
        return reviews.stream().filter(r -> r.getReviewerId().equals(reviewerId)).findFirst();
    }

    void clearReviews() {
        reviews.clear();
    }

    public List<ItemReview> getReviews() {
        return reviews;
    }

    boolean needsNoteButHasNone() {
        return condition.needsNote() && (note == null || note.isBlank());
    }

    public UUID getId() {
        return id;
    }

    public Inspection getInspection() {
        return inspection;
    }

    public String getRoomName() {
        return roomName;
    }

    public RoomType getRoomType() {
        return roomType;
    }

    public int getRoomPosition() {
        return roomPosition;
    }

    public String getName() {
        return name;
    }

    public ItemCategory getCategory() {
        return category;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getPosition() {
        return position;
    }

    public ItemCondition getCondition() {
        return condition;
    }

    public String getNote() {
        return note;
    }

    public UUID getUpdatedBy() {
        return updatedBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<InspectionPhoto> getPhotos() {
        return photos;
    }
}
