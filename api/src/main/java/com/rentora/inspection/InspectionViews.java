package com.rentora.inspection;

import com.rentora.property.ItemCategory;
import com.rentora.property.RoomType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Request and response bodies for inspections. */
public final class InspectionViews {

    private InspectionViews() {}

    public record StartRequest(@NotNull InspectionType type) {}

    public record UpdateItemRequest(@NotNull ItemCondition condition, @Size(max = 1000) String note) {}

    public record AddItemRequest(
            @NotBlank @Size(max = 60) String roomName, @NotBlank @Size(max = 80) String name, @NotNull ItemCategory category) {}

    public record PhotoView(
            UUID id,
            String url,
            String sha256,
            long sizeBytes,
            Integer width,
            Integer height,
            Instant receivedAt,
            String uploadedByName,
            boolean canDelete) {}

    public record ItemView(
            UUID id,
            String name,
            ItemCategory category,
            int quantity,
            ItemCondition condition,
            String note,
            String updatedByName,
            Instant updatedAt,
            List<PhotoView> photos) {}

    public record RoomGroup(String name, RoomType roomType, int checkedItems, List<ItemView> items) {}

    public record InspectionSummary(
            UUID id,
            InspectionType type,
            InspectionStatus status,
            Instant startedAt,
            String startedByName,
            Instant completedAt,
            String completedByName,
            int totalItems,
            int checkedItems,
            int photoCount) {}

    public record InspectionDetail(InspectionSummary summary, boolean editable, List<RoomGroup> rooms) {}
}
