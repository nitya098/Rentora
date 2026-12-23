package com.rentora.inspection;

import com.rentora.inspection.InspectionViews.AmendmentView;
import com.rentora.inspection.InspectionViews.BaselineView;
import com.rentora.inspection.InspectionViews.ComparisonSummary;
import com.rentora.inspection.InspectionViews.InspectionDetail;
import com.rentora.inspection.InspectionViews.InspectionSummary;
import com.rentora.inspection.InspectionViews.ItemView;
import com.rentora.inspection.InspectionViews.PhotoView;
import com.rentora.inspection.InspectionViews.ReviewState;
import com.rentora.inspection.InspectionViews.ReviewView;
import com.rentora.inspection.InspectionViews.RoomGroup;
import com.rentora.inspection.InspectionViews.SignoffView;
import com.rentora.storage.SignedPhotoLinks;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.tenancy.TenancyMember;
import com.rentora.tenancy.TenancyRepository;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Builds inspection views. Must run inside a transaction because it walks lazy associations. */
@Component
class InspectionMapper {

    private final UserRepository users;
    private final SignedPhotoLinks links;
    private final TenancyRepository tenancies;
    private final AmendmentRepository amendments;
    private final Clock clock;

    private final InspectionRepository inspections;

    InspectionMapper(UserRepository users, SignedPhotoLinks links, TenancyRepository tenancies,
            AmendmentRepository amendments, Clock clock, InspectionRepository inspections) {
        this.inspections = inspections;
        this.users = users;
        this.links = links;
        this.tenancies = tenancies;
        this.amendments = amendments;
        this.clock = clock;
    }

    List<InspectionSummary> summaries(List<Inspection> inspections) {
        Map<UUID, User> people = people(inspections, List.of());
        return inspections.stream().map(i -> summary(i, people)).toList();
    }

    InspectionDetail detail(Inspection inspection, UUID viewerId) {
        Tenancy tenancy = tenancies.findById(inspection.getTenancyId()).orElseThrow();
        List<Amendment> notes = amendments.findByInspectionIdOrderByCreatedAtAsc(inspection.getId());
        Map<UUID, InspectionItem> baseline = baseline(inspection);
        Map<UUID, User> people = people(baselineInspections(inspection, baseline),
                Stream.concat(
                        tenancy.getMembers().stream().map(TenancyMember::getUserId),
                        notes.stream().map(Amendment::getAuthorId)).toList());

        Map<String, List<InspectionItem>> byRoom = new LinkedHashMap<>();
        for (InspectionItem item : inspection.getItems()) {
            byRoom.computeIfAbsent(item.getRoomName(), k -> new ArrayList<>()).add(item);
        }
        List<RoomGroup> rooms = byRoom.values().stream().map(items -> new RoomGroup(
                        items.get(0).getRoomName(),
                        items.get(0).getRoomType(),
                        (int) items.stream().filter(i -> i.getCondition() != ItemCondition.NOT_CHECKED).count(),
                        items.stream().map(i -> item(i, people, viewerId, baseline)).toList()))
                .toList();

        Map<UUID, String> itemNames = inspection.getItems().stream()
                .collect(Collectors.toMap(InspectionItem::getId, i -> i.getName() + " (" + i.getRoomName() + ")"));
        return new InspectionDetail(
                summary(inspection, people),
                inspection.getStatus() == InspectionStatus.IN_PROGRESS,
                rooms,
                reviewState(inspection, tenancy, people, viewerId),
                inspection.getSignoffs().stream()
                        .map(s -> new SignoffView(s.getUserId(), name(people, s.getUserId()), s.getRole(), s.getOutcome(), s.getSignedAt()))
                        .toList(),
                notes.stream()
                        .map(a -> new AmendmentView(a.getId(), a.getItemId(), a.getItemId() == null ? null : itemNames.get(a.getItemId()),
                                name(people, a.getAuthorId()), a.getText(), a.getCreatedAt()))
                        .toList(),
                inspection.getType() == InspectionType.MOVE_OUT ? comparison(inspection, baseline) : null);
    }

    ItemView item(InspectionItem item, UUID viewerId) {
        Map<UUID, InspectionItem> baseline = baseline(item.getInspection());
        return item(item, people(baselineInspections(item.getInspection(), baseline), List.of()), viewerId, baseline);
    }

    /** For a move-out inspection, the move-in items its items point at, by ID. Empty for move-in. */
    private Map<UUID, InspectionItem> baseline(Inspection inspection) {
        if (inspection.getType() != InspectionType.MOVE_OUT) {
            return Map.of();
        }
        return inspections.findByTenancyIdAndType(inspection.getTenancyId(), InspectionType.MOVE_IN)
                .map(moveIn -> moveIn.getItems().stream().collect(Collectors.toMap(InspectionItem::getId, Function.identity())))
                .orElse(Map.of());
    }

    private static List<Inspection> baselineInspections(Inspection inspection, Map<UUID, InspectionItem> baseline) {
        return baseline.isEmpty()
                ? List.of(inspection)
                : List.of(inspection, baseline.values().iterator().next().getInspection());
    }

    static ItemChange change(InspectionItem item, Map<UUID, InspectionItem> baseline) {
        InspectionItem before = item.getBaselineItemId() == null ? null : baseline.get(item.getBaselineItemId());
        return ItemChange.between(before == null ? null : before.getCondition(), item.getCondition());
    }

    private static ComparisonSummary comparison(Inspection inspection, Map<UUID, InspectionItem> baseline) {
        Map<ItemChange, Long> counts = inspection.getItems().stream()
                .collect(Collectors.groupingBy(i -> change(i, baseline), Collectors.counting()));
        ToIntFunction<ItemChange> n = c -> counts.getOrDefault(c, 0L).intValue();
        return new ComparisonSummary(n.applyAsInt(ItemChange.WORSE), n.applyAsInt(ItemChange.BETTER),
                n.applyAsInt(ItemChange.SAME), n.applyAsInt(ItemChange.CHANGED), n.applyAsInt(ItemChange.NEW),
                n.applyAsInt(ItemChange.PENDING));
    }

    PhotoView photo(InspectionPhoto photo, UUID viewerId) {
        Map<UUID, User> people = users.findAllById(List.of(photo.getUploadedBy())).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return photo(photo, people, viewerId);
    }

    private ReviewState reviewState(Inspection inspection, Tenancy tenancy, Map<UUID, User> people, UUID viewerId) {
        boolean inReview = inspection.getStatus() == InspectionStatus.COMPLETED;
        List<String> awaiting = inReview
                ? tenancy.getMembers().stream()
                        .filter(m -> !inspection.hasSigned(m.getUserId()))
                        .map(m -> name(people, m.getUserId()))
                        .toList()
                : List.of();
        boolean iAmReviewer = inspection.isReviewer(viewerId);
        int disputes = (int) inspection.getItems().stream()
                .filter(i -> i.getReviews().stream().anyMatch(r -> r.getDecision() == ReviewDecision.DISPUTED))
                .count();
        boolean canFinalize = inReview && (awaiting.isEmpty() || inspection.reviewDeadlinePassed(clock.instant()));
        return new ReviewState(
                iAmReviewer,
                inspection.hasSigned(viewerId),
                iAmReviewer ? (int) inspection.itemsAwaitingReviewBy(viewerId) : 0,
                disputes,
                awaiting,
                canFinalize,
                inReview);
    }

    private ItemView item(InspectionItem item, Map<UUID, User> people, UUID viewerId, Map<UUID, InspectionItem> baseline) {
        InspectionItem before = item.getBaselineItemId() == null ? null : baseline.get(item.getBaselineItemId());
        BaselineView baselineView = item.getInspection().getType() != InspectionType.MOVE_OUT ? null : before == null
                ? new BaselineView(null, null, List.of(), ItemChange.NEW)
                : new BaselineView(before.getCondition(), before.getNote(),
                        before.getPhotos().stream().map(p -> photo(p, people, viewerId)).toList(), change(item, baseline));
        return new ItemView(
                item.getId(),
                item.getName(),
                item.getCategory(),
                item.getQuantity(),
                item.getCondition(),
                item.getNote(),
                item.getUpdatedBy() == null ? null : name(people, item.getUpdatedBy()),
                item.getUpdatedAt(),
                item.getPhotos().stream().map(p -> photo(p, people, viewerId)).toList(),
                item.getReviews().stream()
                        .map(r -> new ReviewView(name(people, r.getReviewerId()), r.getDecision(), r.getComment(),
                                r.getDecidedAt(), r.getReviewerId().equals(viewerId)))
                        .toList(),
                baselineView);
    }

    private PhotoView photo(InspectionPhoto photo, Map<UUID, User> people, UUID viewerId) {
        Inspection inspection = photo.getItem().getInspection();
        boolean deletable = photo.getUploadedBy().equals(viewerId)
                && (inspection.getStatus() == InspectionStatus.IN_PROGRESS
                        || (photo.getPurpose() == PhotoPurpose.DISPUTE && inspection.isReviewer(viewerId)));
        return new PhotoView(
                photo.getId(),
                links.urlFor(photo.getId()),
                photo.getSha256(),
                photo.getSizeBytes(),
                photo.getWidth(),
                photo.getHeight(),
                photo.getReceivedAt(),
                name(people, photo.getUploadedBy()),
                photo.getPurpose(),
                deletable);
    }

    private InspectionSummary summary(Inspection i, Map<UUID, User> people) {
        int photos = i.getItems().stream().mapToInt(item -> item.getPhotos().size()).sum();
        return new InspectionSummary(
                i.getId(),
                i.getType(),
                i.getStatus(),
                i.getStartedAt(),
                name(people, i.getStartedBy()),
                i.getCompletedAt(),
                i.getCompletedBy() == null ? null : name(people, i.getCompletedBy()),
                i.getItems().size(),
                (int) i.checkedCount(),
                photos,
                i.getReviewDeadline(),
                i.getLockedAt(),
                i.getRecordHash());
    }

    private static String name(Map<UUID, User> people, UUID id) {
        return TenancyMapper.displayName(people.get(id));
    }

    /** Loads every user mentioned in these inspections (plus any extra IDs) with one query. */
    private Map<UUID, User> people(List<Inspection> inspections, List<UUID> extra) {
        Set<UUID> ids = new HashSet<>(extra);
        for (Inspection i : inspections) {
            ids.add(i.getStartedBy());
            ids.add(i.getCompletedBy());
            i.getSignoffs().forEach(s -> ids.add(s.getUserId()));
            for (InspectionItem item : i.getItems()) {
                ids.add(item.getUpdatedBy());
                item.getPhotos().forEach(p -> ids.add(p.getUploadedBy()));
                item.getReviews().forEach(r -> ids.add(r.getReviewerId()));
            }
        }
        return users.findAllById(ids.stream().filter(Objects::nonNull).toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }
}
