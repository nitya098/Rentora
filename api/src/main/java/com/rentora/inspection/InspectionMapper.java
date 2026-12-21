package com.rentora.inspection;

import com.rentora.inspection.InspectionViews.InspectionDetail;
import com.rentora.inspection.InspectionViews.InspectionSummary;
import com.rentora.inspection.InspectionViews.ItemView;
import com.rentora.inspection.InspectionViews.PhotoView;
import com.rentora.inspection.InspectionViews.RoomGroup;
import com.rentora.storage.SignedPhotoLinks;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class InspectionMapper {

    private final UserRepository users;
    private final SignedPhotoLinks links;

    InspectionMapper(UserRepository users, SignedPhotoLinks links) {
        this.users = users;
        this.links = links;
    }

    InspectionSummary summary(Inspection inspection) {
        return summary(inspection, people(List.of(inspection)));
    }

    List<InspectionSummary> summaries(List<Inspection> inspections) {
        Map<UUID, User> people = people(inspections);
        return inspections.stream().map(i -> summary(i, people)).toList();
    }

    InspectionDetail detail(Inspection inspection, UUID viewerId) {
        Map<UUID, User> people = people(List.of(inspection));
        Map<String, List<InspectionItem>> byRoom = new LinkedHashMap<>();
        for (InspectionItem item : inspection.getItems()) {
            byRoom.computeIfAbsent(item.getRoomName(), k -> new ArrayList<>()).add(item);
        }
        boolean editable = inspection.getStatus() == InspectionStatus.IN_PROGRESS;
        List<RoomGroup> rooms = byRoom.values().stream().map(items -> new RoomGroup(
                        items.get(0).getRoomName(),
                        items.get(0).getRoomType(),
                        (int) items.stream().filter(i -> i.getCondition() != ItemCondition.NOT_CHECKED).count(),
                        items.stream().map(i -> item(i, people, viewerId, editable)).toList()))
                .toList();
        return new InspectionDetail(summary(inspection, people), editable, rooms);
    }

    ItemView item(InspectionItem item, UUID viewerId) {
        Map<UUID, User> people = people(List.of(item.getInspection()));
        return item(item, people, viewerId, item.getInspection().getStatus() == InspectionStatus.IN_PROGRESS);
    }

    PhotoView photo(InspectionPhoto photo, Map<UUID, User> people, UUID viewerId, boolean editable) {
        return new PhotoView(
                photo.getId(),
                links.urlFor(photo.getId()),
                photo.getSha256(),
                photo.getSizeBytes(),
                photo.getWidth(),
                photo.getHeight(),
                photo.getReceivedAt(),
                TenancyMapper.displayName(people.get(photo.getUploadedBy())),
                editable && photo.getUploadedBy().equals(viewerId));
    }

    PhotoView photo(InspectionPhoto photo, UUID viewerId) {
        Map<UUID, User> people = users.findAllById(List.of(photo.getUploadedBy())).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return photo(photo, people, viewerId, true);
    }

    private ItemView item(InspectionItem item, Map<UUID, User> people, UUID viewerId, boolean editable) {
        return new ItemView(
                item.getId(),
                item.getName(),
                item.getCategory(),
                item.getQuantity(),
                item.getCondition(),
                item.getNote(),
                item.getUpdatedBy() == null ? null : TenancyMapper.displayName(people.get(item.getUpdatedBy())),
                item.getUpdatedAt(),
                item.getPhotos().stream().map(p -> photo(p, people, viewerId, editable)).toList());
    }

    private InspectionSummary summary(Inspection i, Map<UUID, User> people) {
        int photos = i.getItems().stream().mapToInt(item -> item.getPhotos().size()).sum();
        return new InspectionSummary(
                i.getId(),
                i.getType(),
                i.getStatus(),
                i.getStartedAt(),
                TenancyMapper.displayName(people.get(i.getStartedBy())),
                i.getCompletedAt(),
                i.getCompletedBy() == null ? null : TenancyMapper.displayName(people.get(i.getCompletedBy())),
                i.getItems().size(),
                (int) i.checkedCount(),
                photos);
    }

    /** Loads every user mentioned anywhere in these inspections with one query. */
    private Map<UUID, User> people(List<Inspection> inspections) {
        Set<UUID> ids = new HashSet<>();
        for (Inspection i : inspections) {
            ids.add(i.getStartedBy());
            ids.add(i.getCompletedBy());
            for (InspectionItem item : i.getItems()) {
                ids.add(item.getUpdatedBy());
                item.getPhotos().forEach(p -> ids.add(p.getUploadedBy()));
            }
        }
        ids.remove(null);
        return users.findAllById(ids.stream().filter(Objects::nonNull).toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }
}
