package com.rentora.inspection;

import com.rentora.audit.AuditLog;
import com.rentora.common.web.ApiException;
import com.rentora.common.web.WebLinks;
import com.rentora.inspection.InspectionViews.AddItemRequest;
import com.rentora.inspection.InspectionViews.InspectionDetail;
import com.rentora.inspection.InspectionViews.InspectionSummary;
import com.rentora.inspection.InspectionViews.ItemView;
import com.rentora.inspection.InspectionViews.UpdateItemRequest;
import com.rentora.property.Room;
import com.rentora.property.RoomItem;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyAccess;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.tenancy.TenancyRole;
import com.rentora.tenancy.TenancyStatus;
import com.rentora.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Inspections (move-in and move-out): start, record each item's condition, complete or reopen. */
@Service
public class InspectionService {

    /** 30 rooms × 40 items, plus room for additions during the walkthrough. */
    static final int MAX_ITEMS = 1500;

    private final InspectionRepository inspections;
    private final TenancyAccess access;
    private final InspectionMapper mapper;
    private final UserRepository users;
    private final AuditLog audit;
    private final Clock clock;
    private final InspectionProperties properties;
    private final InspectionMailer mailer;
    private final WebLinks links;
    private final MoveOutRules moveOutRules;

    public InspectionService(InspectionRepository inspections, TenancyAccess access, InspectionMapper mapper,
            UserRepository users, AuditLog audit, Clock clock, InspectionProperties properties, InspectionMailer mailer,
            WebLinks links, MoveOutRules moveOutRules) {
        this.moveOutRules = moveOutRules;
        this.inspections = inspections;
        this.access = access;
        this.mapper = mapper;
        this.users = users;
        this.audit = audit;
        this.clock = clock;
        this.properties = properties;
        this.mailer = mailer;
        this.links = links;
    }

    @Transactional(readOnly = true)
    public List<InspectionSummary> list(UUID tenancyId, UUID userId) {
        access.requireMember(tenancyId, userId);
        return mapper.summaries(inspections.findByTenancyIdOrderByStartedAtAsc(tenancyId));
    }

    @Transactional
    public InspectionDetail start(UUID tenancyId, UUID userId, InspectionType type) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        if (tenancy.getStatus() == TenancyStatus.CANCELLED) {
            throw new ApiException(HttpStatus.CONFLICT, "Tenancy cancelled", "This tenancy has been cancelled.");
        }
        if (inspections.existsByTenancyIdAndType(tenancyId, type)) {
            throw new ApiException(HttpStatus.CONFLICT, "Already started", "The " + label(type) + " inspection has already been started.");
        }
        Instant now = clock.instant();
        Inspection inspection = new Inspection(tenancyId, type, userId, now);
        int rooms;
        if (type == InspectionType.MOVE_IN) {
            rooms = copyChecklist(tenancy, inspection, now);
        } else {
            MoveOutRules.Eligibility eligibility = moveOutRules.check(tenancy);
            if (!eligibility.allowed()) {
                throw new ApiException(HttpStatus.CONFLICT, "Not yet", eligibility.reason());
            }
            rooms = copyMoveIn(inspections.findByTenancyIdAndType(tenancyId, InspectionType.MOVE_IN).orElseThrow(), inspection, now);
        }
        inspections.save(inspection);
        audit.record(tenancyId, userId, "INSPECTION_STARTED", "%s started the %s inspection (%d items in %d rooms)"
                .formatted(name(userId), label(type), inspection.getItems().size(), rooms));
        return mapper.detail(inspection, userId);
    }

    /** Move-in: the property's room checklist as it stands now. */
    private static int copyChecklist(Tenancy tenancy, Inspection inspection, Instant now) {
        List<Room> rooms = tenancy.getProperty().getRooms();
        if (rooms.stream().allMatch(r -> r.getItems().isEmpty())) {
            throw new ApiException(HttpStatus.CONFLICT, "No checklist", "Add rooms and items before starting the inspection.");
        }
        int roomPosition = 0;
        for (Room room : rooms) {
            int position = 0;
            for (RoomItem item : room.getItems()) {
                inspection.addItem(new ItemSnapshot(room.getName(), room.getRoomType(), roomPosition, item.getName(),
                        item.getCategory(), item.getQuantity(), position++), now);
            }
            roomPosition++;
        }
        return rooms.size();
    }

    /**
     * Move-out: exactly the items of the locked move-in record (including any added during that walkthrough),
     * each linked to its move-in counterpart for the before/after comparison.
     */
    private static int copyMoveIn(Inspection moveIn, Inspection inspection, Instant now) {
        List<InspectionItem> items = moveIn.getItems().stream()
                .sorted(Comparator.comparingInt(InspectionItem::getRoomPosition).thenComparingInt(InspectionItem::getPosition))
                .toList();
        for (InspectionItem before : items) {
            inspection.addItem(new ItemSnapshot(before.getRoomName(), before.getRoomType(), before.getRoomPosition(),
                    before.getName(), before.getCategory(), before.getQuantity(), before.getPosition()), now)
                    .linkBaseline(before.getId());
        }
        return (int) items.stream().map(InspectionItem::getRoomName).distinct().count();
    }

    static String label(InspectionType type) {
        return type == InspectionType.MOVE_IN ? "move-in" : "move-out";
    }

    @Transactional(readOnly = true)
    public InspectionDetail get(UUID tenancyId, UUID inspectionId, UUID userId) {
        return mapper.detail(load(tenancyId, inspectionId, userId), userId);
    }

    @Transactional
    public ItemView updateItem(UUID tenancyId, UUID inspectionId, UUID itemId, UUID userId, UpdateItemRequest request) {
        Inspection inspection = loadForUpdate(tenancyId, inspectionId, userId);
        inspection.requireInProgress();
        InspectionItem item = item(inspection, itemId);
        String note = request.note() == null || request.note().isBlank() ? null : request.note().strip();
        Instant now = clock.instant();
        item.record(request.condition(), note, userId, now);
        inspection.touch(now);
        return mapper.item(item, userId);
    }

    @Transactional
    public InspectionDetail addItem(UUID tenancyId, UUID inspectionId, UUID userId, AddItemRequest request) {
        Inspection inspection = loadForUpdate(tenancyId, inspectionId, userId);
        inspection.requireInProgress();
        if (inspection.getItems().size() >= MAX_ITEMS) {
            throw new ApiException(HttpStatus.CONFLICT, "Too many items", "This inspection can't take more items.");
        }
        List<InspectionItem> roomItems = inspection.getItems().stream()
                .filter(i -> i.getRoomName().equals(request.roomName().strip()))
                .toList();
        if (roomItems.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Room not found", "That room isn't part of this inspection.");
        }
        InspectionItem last = roomItems.get(roomItems.size() - 1);
        Instant now = clock.instant();
        inspection.addItem(new ItemSnapshot(last.getRoomName(), last.getRoomType(), last.getRoomPosition(),
                request.name().strip(), request.category(), 1, last.getPosition() + 1), now);
        inspection.touch(now);
        inspections.flush();
        audit.record(tenancyId, userId, "INSPECTION_ITEM_ADDED", "%s added “%s” to %s during the inspection"
                .formatted(name(userId), request.name().strip(), last.getRoomName()));
        return mapper.detail(inspection, userId);
    }

    @Transactional
    public InspectionDetail complete(UUID tenancyId, UUID inspectionId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        Inspection inspection = loadForUpdate(tenancyId, inspectionId, userId);
        TenancyRole role = tenancy.member(userId).orElseThrow().getRole();
        inspection.complete(userId, role, clock.instant(), properties.reviewPeriod());
        long problems = inspection.getItems().stream()
                .filter(i -> i.getCondition() != ItemCondition.GOOD && i.getCondition() != ItemCondition.NOT_APPLICABLE)
                .count();
        int photos = inspection.getItems().stream().mapToInt(i -> i.getPhotos().size()).sum();
        audit.record(tenancyId, userId, "INSPECTION_COMPLETED",
                "%s marked the %s inspection complete: %d items, %d noted as worn, damaged or missing, %d photos"
                        .formatted(name(userId), label(inspection.getType()), inspection.getItems().size(), problems, photos));
        notifyReviewers(tenancy, inspection, userId);
        return mapper.detail(inspection, userId);
    }

    private void notifyReviewers(Tenancy tenancy, Inspection inspection, UUID completerId) {
        String completer = name(completerId);
        String link = inspection.getType() == InspectionType.MOVE_IN
                ? links.moveInUrl(tenancy.getId()) : links.moveOutUrl(tenancy.getId());
        tenancy.getMembers().stream()
                .filter(m -> !m.getUserId().equals(completerId))
                .forEach(m -> users.findById(m.getUserId()).ifPresent(u -> mailer.reviewRequested(
                        u.getEmail(), TenancyMapper.displayName(u), completer, tenancy.getProperty().getNickname(),
                        inspection.getReviewDeadline(), link, inspection.getType())));
    }

    @Transactional
    public InspectionDetail reopen(UUID tenancyId, UUID inspectionId, UUID userId) {
        Inspection inspection = loadForUpdate(tenancyId, inspectionId, userId);
        inspection.reopen(clock.instant());
        audit.record(tenancyId, userId, "INSPECTION_REOPENED",
                "%s reopened the %s inspection for changes; any reviews and signatures were cleared"
                        .formatted(name(userId), label(inspection.getType())));
        return mapper.detail(inspection, userId);
    }

    Inspection load(UUID tenancyId, UUID inspectionId, UUID userId) {
        access.requireMember(tenancyId, userId);
        return inspections.findByIdAndTenancyId(inspectionId, tenancyId).orElseThrow(InspectionService::notFound);
    }

    /** Like {@link #load}, for a change: holds the inspection's row lock until the transaction ends. */
    Inspection loadForUpdate(UUID tenancyId, UUID inspectionId, UUID userId) {
        access.requireMember(tenancyId, userId);
        return inspections.findForUpdateByIdAndTenancyId(inspectionId, tenancyId).orElseThrow(InspectionService::notFound);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "Inspection not found", "We couldn't find that inspection.");
    }

    static InspectionItem item(Inspection inspection, UUID itemId) {
        return inspection.findItem(itemId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Item not found", "We couldn't find that item."));
    }

    String name(UUID userId) {
        return TenancyMapper.displayName(users.findById(userId).orElse(null));
    }
}
