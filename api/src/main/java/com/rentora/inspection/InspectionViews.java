package com.rentora.inspection;

import com.rentora.property.ItemCategory;
import com.rentora.property.RoomType;
import com.rentora.tenancy.TenancyRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Request and response bodies for inspections. */
public final class InspectionViews {

    private InspectionViews() {}

    // ---- requests ----

    public record StartRequest(@NotNull InspectionType type) {}

    public record UpdateItemRequest(@NotNull ItemCondition condition, @Size(max = 1000) @Nullable String note) {}

    public record AddItemRequest(
            @NotBlank @Size(max = 60) String roomName, @NotBlank @Size(max = 80) String name, @NotNull ItemCategory category) {}

    public record ReviewRequest(@NotNull ReviewDecision decision, @Size(max = 1000) @Nullable String comment) {}

    public record AmendRequest(@Nullable UUID itemId, @NotBlank @Size(max = 2000) String text) {}

    // ---- responses ----

    public record PhotoView(
            UUID id,
            String url,
            String sha256,
            long sizeBytes,
            @Nullable Integer width,
            @Nullable Integer height,
            Instant receivedAt,
            String uploadedByName,
            PhotoPurpose purpose,
            boolean canDelete) {}

    public record ReviewView(String reviewerName, ReviewDecision decision, @Nullable String comment, Instant decidedAt, boolean mine) {}

    public record ItemView(
            UUID id,
            String name,
            ItemCategory category,
            int quantity,
            ItemCondition condition,
            @Nullable String note,
            @Nullable String updatedByName,
            @Nullable Instant updatedAt,
            List<PhotoView> photos,
            List<ReviewView> reviews,
            @Nullable BaselineView baseline) {}

    /** On a move-out item: the same item as recorded at move-in, and how it changed. */
    public record BaselineView(@Nullable ItemCondition condition, @Nullable String note, List<PhotoView> photos, ItemChange change) {}

    /** Move-out only: how many items changed since move-in. */
    public record ComparisonSummary(int worse, int better, int same, int changed, int added, int pending) {}

    public record RoomGroup(String name, RoomType roomType, int checkedItems, List<ItemView> items) {}

    public record InspectionSummary(
            UUID id,
            InspectionType type,
            InspectionStatus status,
            Instant startedAt,
            String startedByName,
            @Nullable Instant completedAt,
            @Nullable String completedByName,
            int totalItems,
            int checkedItems,
            int photoCount,
            @Nullable Instant reviewDeadline,
            @Nullable Instant lockedAt,
            @Nullable String recordHash) {}

    public record SignoffView(UUID userId, String name, TenancyRole role, SignoffOutcome outcome, Instant at) {}

    public record AmendmentView(UUID id, @Nullable UUID itemId, @Nullable String itemName, String authorName, String text, Instant createdAt) {}

    /**
     * What the viewer can do now. {@code itemsAwaitingMyReview} counts down as they review; {@code
     * awaitingSignatureFrom} lists members who haven't signed yet.
     */
    public record ReviewState(
            boolean iAmReviewer,
            boolean iHaveSigned,
            int itemsAwaitingMyReview,
            int disputedItems,
            List<String> awaitingSignatureFrom,
            boolean canFinalize,
            boolean canReopen) {}

    public record InspectionDetail(
            InspectionSummary summary,
            boolean editable,
            List<RoomGroup> rooms,
            ReviewState review,
            List<SignoffView> signoffs,
            List<AmendmentView> amendments,
            @Nullable ComparisonSummary comparison) {}

    public record VerificationView(
            String storedFingerprint,
            String recomputedFingerprint,
            boolean recordMatches,
            int photosChecked,
            int photosMismatched,
            boolean intact,
            Instant checkedAt) {}
}
