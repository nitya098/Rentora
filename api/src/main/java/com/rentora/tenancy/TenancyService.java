package com.rentora.tenancy;

import com.rentora.audit.AuditEvent;
import com.rentora.audit.AuditEventRepository;
import com.rentora.audit.AuditLog;
import com.rentora.common.money.Money;
import com.rentora.property.Property;
import com.rentora.property.PropertyRepository;
import com.rentora.property.Room;
import com.rentora.property.RoomTemplates;
import com.rentora.tenancy.TenancyRequests.CreateTenancyRequest;
import com.rentora.tenancy.TenancyRequests.PropertyRequest;
import com.rentora.tenancy.TenancyRequests.TermsRequest;
import com.rentora.tenancy.TenancyViews.ActivityView;
import com.rentora.tenancy.TenancyViews.TenancyDetail;
import com.rentora.tenancy.TenancyViews.TenancySummary;
import com.rentora.tenancy.invite.TenancyInviteRepository;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenancyService {

    private final TenancyRepository tenancies;
    private final PropertyRepository properties;
    private final TenancyInviteRepository invites;
    private final TenancyAccess access;
    private final TenancyMapper mapper;
    private final UserRepository users;
    private final AuditLog audit;
    private final AuditEventRepository auditEvents;
    private final Clock clock;

    public TenancyService(
            TenancyRepository tenancies,
            PropertyRepository properties,
            TenancyInviteRepository invites,
            TenancyAccess access,
            TenancyMapper mapper,
            UserRepository users,
            AuditLog audit,
            AuditEventRepository auditEvents,
            Clock clock) {
        this.tenancies = tenancies;
        this.properties = properties;
        this.invites = invites;
        this.access = access;
        this.mapper = mapper;
        this.users = users;
        this.audit = audit;
        this.auditEvents = auditEvents;
        this.clock = clock;
    }

    @Transactional
    public TenancyDetail create(UUID userId, CreateTenancyRequest request) {
        Instant now = clock.instant();
        Property property = new Property(request.property().toDetails(), userId, now);
        for (RoomTemplates.RoomTemplate template : RoomTemplates.rooms(request.layout())) {
            Room room = property.addRoom(template.name(), template.type(), now);
            RoomTemplates.defaultItems(template.type()).forEach(i -> room.addItem(i.name(), i.category(), 1, now));
        }
        properties.save(property);

        Tenancy tenancy = tenancies.save(new Tenancy(property, request.terms().toTerms(), userId, request.myRole(), now));
        audit.record(tenancy.getId(), userId, "TENANCY_CREATED", "%s created the tenancy for %s as %s, at %s a month"
                .formatted(name(userId), property.getNickname(), request.myRole().label(),
                        Money.format(request.terms().monthlyRentPaise())));
        return detail(tenancy, userId);
    }

    @Transactional(readOnly = true)
    public List<TenancySummary> list(UUID userId) {
        return mapper.summaries(tenancies.findAllForMember(userId), userId);
    }

    @Transactional(readOnly = true)
    public TenancyDetail get(UUID tenancyId, UUID userId) {
        return detail(access.requireMember(tenancyId, userId), userId);
    }

    @Transactional
    public TenancyDetail updateTerms(UUID tenancyId, UUID userId, TermsRequest request) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        TenancyTerms before = tenancy.terms();
        if (tenancy.updateTerms(request.toTerms(), userId, clock.instant())) {
            audit.record(tenancyId, userId, "TERMS_CHANGED", "%s changed the terms (%s). Everyone else must confirm again."
                    .formatted(name(userId), describeChanges(before, tenancy.terms())));
        }
        return detail(tenancy, userId);
    }

    @Transactional
    public TenancyDetail updateProperty(UUID tenancyId, UUID userId, PropertyRequest request) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        tenancy.requireEditable();
        Instant now = clock.instant();
        if (tenancy.getProperty().update(request.toDetails(), now)) {
            tenancy.detailsChanged(userId, now);
            audit.record(tenancyId, userId, "PROPERTY_CHANGED",
                    "%s changed the property details. Everyone else must confirm again.".formatted(name(userId)));
        }
        return detail(tenancy, userId);
    }

    @Transactional
    public TenancyDetail confirm(UUID tenancyId, UUID userId, int version) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        boolean alreadyConfirmed = tenancy.member(userId).orElseThrow().hasConfirmed(tenancy.getTermsVersion());
        tenancy.confirm(userId, version, clock.instant());
        if (!alreadyConfirmed) {
            audit.record(tenancyId, userId, "TERMS_CONFIRMED",
                    "%s confirmed version %d of the details".formatted(name(userId), version));
        }
        if (tenancy.getStatus() == TenancyStatus.ACTIVE) {
            audit.record(tenancyId, userId, "TENANCY_ACTIVATED",
                    "Everyone confirmed the same details. The tenancy is now active and its details are locked.");
        }
        return detail(tenancy, userId);
    }

    @Transactional
    public TenancyDetail cancel(UUID tenancyId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        tenancy.cancel(clock.instant());
        audit.record(tenancyId, userId, "TENANCY_CANCELLED", "%s cancelled the tenancy".formatted(name(userId)));
        return detail(tenancy, userId);
    }

    @Transactional(readOnly = true)
    public List<ActivityView> activity(UUID tenancyId, UUID userId) {
        access.requireMember(tenancyId, userId);
        List<AuditEvent> events = auditEvents.findByTenancyIdOrderByCreatedAtDesc(tenancyId, PageRequest.of(0, 200));
        Map<UUID, User> actors = users.findAllById(events.stream().map(AuditEvent::getActorId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return events.stream()
                .map(e -> new ActivityView(e.getId(), e.getAction(), e.getSummary(),
                        e.getActorId() == null ? "Rentora" : TenancyMapper.displayName(actors.get(e.getActorId())),
                        e.getCreatedAt()))
                .toList();
    }

    TenancyDetail detail(Tenancy tenancy, UUID viewerId) {
        return mapper.detail(tenancy, viewerId, invites.findPending(tenancy.getId(), clock.instant()));
    }

    private String name(UUID userId) {
        return TenancyMapper.displayName(users.findById(userId).orElse(null));
    }

    static String describeChanges(TenancyTerms before, TenancyTerms after) {
        List<String> changes = new ArrayList<>();
        if (before.monthlyRentPaise() != after.monthlyRentPaise()) {
            changes.add("rent " + Money.format(before.monthlyRentPaise()) + " → " + Money.format(after.monthlyRentPaise()));
        }
        if (before.securityDepositPaise() != after.securityDepositPaise()) {
            changes.add("deposit " + Money.format(before.securityDepositPaise()) + " → "
                    + Money.format(after.securityDepositPaise()));
        }
        if (before.rentDueDay() != after.rentDueDay()) {
            changes.add("due day " + before.rentDueDay() + " → " + after.rentDueDay());
        }
        if (!before.startDate().equals(after.startDate())) {
            changes.add("start " + before.startDate() + " → " + after.startDate());
        }
        if (before.endDate() == null ? after.endDate() != null : !before.endDate().equals(after.endDate())) {
            changes.add("end " + (before.endDate() == null ? "none" : before.endDate()) + " → "
                    + (after.endDate() == null ? "none" : after.endDate()));
        }
        if (before.noticePeriodDays() != after.noticePeriodDays()) {
            changes.add("notice " + before.noticePeriodDays() + " → " + after.noticePeriodDays() + " days");
        }
        return String.join(", ", changes);
    }
}
