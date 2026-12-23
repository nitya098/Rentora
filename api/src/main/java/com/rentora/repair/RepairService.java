package com.rentora.repair;

import com.rentora.audit.AuditLog;
import com.rentora.common.money.Money;
import com.rentora.common.web.ApiException;
import com.rentora.common.web.WebLinks;
import com.rentora.property.Room;
import com.rentora.repair.RepairViews.Actions;
import com.rentora.repair.RepairViews.EventView;
import com.rentora.repair.RepairViews.PhotoView;
import com.rentora.repair.RepairViews.RaiseRequest;
import com.rentora.repair.RepairViews.ResolveRequest;
import com.rentora.repair.RepairViews.TicketDetail;
import com.rentora.repair.RepairViews.TicketList;
import com.rentora.repair.RepairViews.TicketSummary;
import com.rentora.storage.PhotoUploads;
import com.rentora.storage.SignedPhotoLinks;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyAccess;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.tenancy.TenancyRepository;
import com.rentora.tenancy.TenancyRole;
import com.rentora.tenancy.TenancyStatus;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Repair tickets: raised by anyone in an active tenancy, worked by the landlord, confirmed by a tenant.
 * Every step lands in the ticket's append-only history, and the other side is emailed.
 */
@Service
public class RepairService {

    static final int MAX_PHOTOS_PER_TICKET = 20;

    private final TenancyAccess access;
    private final RepairTicketRepository tickets;
    private final RepairEventRepository events;
    private final RepairPhotoRepository photos;
    private final PhotoUploads uploads;
    private final SignedPhotoLinks links;
    private final UserRepository users;
    private final AuditLog audit;
    private final RepairMailer mailer;
    private final WebLinks webLinks;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final TenancyRepository tenancies;

    public RepairService(TenancyRepository tenancies, TenancyAccess access, RepairTicketRepository tickets, RepairEventRepository events,
            RepairPhotoRepository photos, PhotoUploads uploads, SignedPhotoLinks links, UserRepository users,
            AuditLog audit, RepairMailer mailer, WebLinks webLinks, JdbcClient jdbc, Clock clock) {
        this.tenancies = tenancies;
        this.access = access;
        this.tickets = tickets;
        this.events = events;
        this.photos = photos;
        this.uploads = uploads;
        this.links = links;
        this.users = users;
        this.audit = audit;
        this.mailer = mailer;
        this.webLinks = webLinks;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    // ---- reading ----

    @Transactional(readOnly = true)
    public TicketList list(UUID tenancyId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        Instant now = clock.instant();
        List<RepairTicket> all = tickets.findByTenancyId(tenancyId);
        List<UUID> ids = all.stream().map(RepairTicket::getId).toList();
        Map<UUID, Long> photoCounts = ids.isEmpty() ? Map.of() : counts(photos.countByTicket(ids));
        Map<UUID, Long> commentCounts = ids.isEmpty() ? Map.of() : counts(events.countComments(ids));
        Map<UUID, User> people = people(all.stream().map(RepairTicket::getRaisedBy).toList());
        List<TicketSummary> summaries = all.stream()
                // Open tickets first (urgent before normal before low, overdue first), then the rest, newest first.
                .sorted(Comparator.comparing((RepairTicket t) -> !t.getStatus().isWithLandlord() && t.getStatus() != RepairStatus.RESOLVED)
                        .thenComparing(t -> t.getStatus() == RepairStatus.RESOLVED)
                        .thenComparing(t -> !t.isOverdue(now))
                        .thenComparing(RepairTicket::getUrgency)
                        .thenComparing(RepairTicket::getRaisedAt, Comparator.reverseOrder()))
                .map(t -> summary(t, people, now, photoCounts.getOrDefault(t.getId(), 0L).intValue(),
                        commentCounts.getOrDefault(t.getId(), 0L).intValue()))
                .toList();
        return new TicketList(
                (int) all.stream().filter(t -> t.getStatus().isWithLandlord()).count(),
                (int) all.stream().filter(t -> t.isOverdue(now)).count(),
                (int) all.stream().filter(t -> t.getStatus() == RepairStatus.RESOLVED).count(),
                summaries,
                tenancy.getStatus() == TenancyStatus.ACTIVE,
                tenancy.getProperty().getRooms().stream().map(Room::getName).toList());
    }

    @Transactional(readOnly = true)
    public TicketDetail get(UUID tenancyId, UUID ticketId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        RepairTicket ticket = tickets.findById(ticketId)
                .filter(t -> t.getTenancyId().equals(tenancyId))
                .orElseThrow(RepairService::notFound);
        return detail(tenancy, ticket, userId);
    }

    /** All of a tenancy's tickets, for other features (settlement evidence). No access check. */
    @Transactional(readOnly = true)
    public List<RepairTicket> ticketsOf(UUID tenancyId) {
        return tickets.findByTenancyId(tenancyId);
    }

    // ---- changes ----

    @Transactional
    public TicketDetail raise(UUID tenancyId, UUID userId, RaiseRequest request) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        if (tenancy.getStatus() != TenancyStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "Tenancy not active", "Repairs can be raised once the tenancy is active.");
        }
        String room = blankToNull(request.roomName());
        if (room != null && tenancy.getProperty().getRooms().stream().noneMatch(r -> r.getName().equals(room))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown room", "Pick one of the property's rooms, or leave it empty.");
        }
        // Numbers are per tenancy; lock the tenancy row so two tickets raised at once don't get the same number.
        jdbc.sql("select id from tenancies where id = :id for update").param("id", tenancyId).query().singleRow();
        Instant now = clock.instant();
        RepairTicket ticket = new RepairTicket(tenancyId, tickets.maxNumber(tenancyId) + 1, request.title().strip(),
                request.description().strip(), request.category(), request.urgency(), room, userId, now);
        tickets.save(ticket);
        events.save(new RepairEvent(ticket.getId(), userId, RepairEventKind.RAISED, null, now));
        String who = name(userId);
        audit.record(tenancyId, userId, "REPAIR_RAISED", "%s raised repair %s (%s)"
                .formatted(who, label(ticket), ticket.getUrgency().name().toLowerCase()));
        notifyOthers(tenancy, ticket, userId, who + " reported a repair: " + label(ticket), ticket.getDescription());
        return detail(tenancy, ticket, userId);
    }

    @Transactional
    public TicketDetail comment(UUID tenancyId, UUID ticketId, UUID userId, String message) {
        Change c = begin(tenancyId, ticketId, userId);
        if (c.ticket.getStatus().isFinished()) {
            throw new ApiException(HttpStatus.CONFLICT, "Ticket closed", "This ticket is closed. Raise a new one if needed.");
        }
        String text = requireText(message, "Write a message.");
        c.ticket.touch(c.now);
        events.save(new RepairEvent(ticketId, userId, RepairEventKind.COMMENT, text, c.now));
        notifyOthers(c.tenancy, c.ticket, userId, name(userId) + " commented on " + label(c.ticket), text);
        return detail(c.tenancy, c.ticket, userId);
    }

    @Transactional
    public TicketDetail addPhoto(UUID tenancyId, UUID ticketId, UUID userId, MultipartFile file) {
        Change c = begin(tenancyId, ticketId, userId);
        if (c.ticket.getStatus().isFinished()) {
            throw new ApiException(HttpStatus.CONFLICT, "Ticket closed", "Photos can't be added to a closed ticket.");
        }
        if (photos.countByTicketId(ticketId) >= MAX_PHOTOS_PER_TICKET) {
            throw new ApiException(HttpStatus.CONFLICT, "Too many photos", "A ticket can have at most " + MAX_PHOTOS_PER_TICKET + " photos.");
        }
        PhotoUploads.Stored stored = uploads.store("repairs/" + ticketId, file);
        RepairEvent event = events.save(new RepairEvent(ticketId, userId, RepairEventKind.PHOTO, null, c.now));
        photos.save(new RepairPhoto(ticketId, event.getId(), userId, stored, c.now));
        c.ticket.touch(c.now);
        return detail(c.tenancy, c.ticket, userId);
    }

    @Transactional
    public TicketDetail acknowledge(UUID tenancyId, UUID ticketId, UUID userId, String message) {
        Change c = begin(tenancyId, ticketId, userId).requireRole(TenancyRole.LANDLORD);
        c.ticket.acknowledge(c.now);
        return finish(c, RepairEventKind.ACKNOWLEDGED, message, name(userId) + " acknowledged " + label(c.ticket));
    }

    @Transactional
    public TicketDetail start(UUID tenancyId, UUID ticketId, UUID userId, String message) {
        Change c = begin(tenancyId, ticketId, userId).requireRole(TenancyRole.LANDLORD);
        c.ticket.start(c.now);
        return finish(c, RepairEventKind.STARTED, message, name(userId) + " started work on " + label(c.ticket));
    }

    @Transactional
    public TicketDetail resolve(UUID tenancyId, UUID ticketId, UUID userId, ResolveRequest request) {
        Change c = begin(tenancyId, ticketId, userId).requireRole(TenancyRole.LANDLORD);
        if (request.costPaise() != null && request.costBorneBy() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Who paid?", "Say who paid for the repair.");
        }
        c.ticket.resolve(request.costPaise(), request.costBorneBy(), c.now);
        String cost = request.costPaise() == null ? null
                : "Cost " + Money.format(request.costPaise()) + ", paid by " + request.costBorneBy().name().toLowerCase();
        String message = blankToNull(request.message());
        String text = cost == null ? message : message == null ? cost + "." : message + "\n" + cost + ".";
        audit.record(tenancyId, userId, "REPAIR_RESOLVED", name(userId) + " marked " + label(c.ticket) + " fixed"
                + (cost == null ? "" : " (" + cost + ")"));
        return finish(c, RepairEventKind.RESOLVED, text, name(userId) + " marked " + label(c.ticket) + " fixed");
    }

    @Transactional
    public TicketDetail close(UUID tenancyId, UUID ticketId, UUID userId, String message) {
        Change c = begin(tenancyId, ticketId, userId).requireRole(TenancyRole.TENANT);
        c.ticket.close(c.now);
        audit.record(tenancyId, userId, "REPAIR_CLOSED", name(userId) + " confirmed " + label(c.ticket) + " is fixed");
        return finish(c, RepairEventKind.CLOSED, message, name(userId) + " confirmed " + label(c.ticket) + " is fixed");
    }

    @Transactional
    public TicketDetail reopen(UUID tenancyId, UUID ticketId, UUID userId, String reason) {
        Change c = begin(tenancyId, ticketId, userId).requireRole(TenancyRole.TENANT);
        String why = requireText(reason, "Say what's still wrong.");
        c.ticket.reopen(c.now);
        audit.record(tenancyId, userId, "REPAIR_REOPENED", name(userId) + " reopened " + label(c.ticket) + ": " + why);
        return finish(c, RepairEventKind.REOPENED, why, name(userId) + " says " + label(c.ticket) + " isn't fixed");
    }

    @Transactional
    public TicketDetail cancel(UUID tenancyId, UUID ticketId, UUID userId, String reason) {
        Change c = begin(tenancyId, ticketId, userId);
        if (!c.ticket.getRaisedBy().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Not your ticket", "Only the person who raised a ticket can cancel it.");
        }
        c.ticket.cancel(c.now);
        audit.record(tenancyId, userId, "REPAIR_CANCELLED", name(userId) + " cancelled " + label(c.ticket));
        return finish(c, RepairEventKind.CANCELLED, reason, name(userId) + " cancelled " + label(c.ticket));
    }

    // ---- background ----

    /** Emails the landlord once about each ticket past its response time. Returns how many were sent. */
    @Transactional
    public int notifyOverdue() {
        Instant now = clock.instant();
        int sent = 0;
        for (UUID id : tickets.findOverdueUnnotified(now)) {
            RepairTicket ticket = tickets.findById(id).orElseThrow();
            Tenancy tenancy = tenancies.findById(ticket.getTenancyId()).orElseThrow();
            ticket.markOverdueNotified(now);
            long hours = (Duration.between(ticket.getRaisedAt(), now).toMinutes() + 30) / 60;
            String ago = hours < 48 ? hours + " hours ago" : hours / 24 + " days ago";
            for (var member : tenancy.getMembers()) {
                if (member.getRole() == TenancyRole.LANDLORD) {
                    users.findById(member.getUserId()).ifPresent(u -> mailer.overdue(u.getEmail(),
                            TenancyMapper.displayName(u), tenancy.getProperty().getNickname(), label(ticket), ago,
                            webLinks.repairsUrl(tenancy.getId()) + "/" + ticket.getId()));
                    sent++;
                }
            }
        }
        return sent;
    }

    /** Tickets marked fixed a week ago with no reply from the tenants are closed. Returns how many. */
    @Transactional
    public int autoClose(Duration after) {
        Instant now = clock.instant();
        int closed = 0;
        for (UUID id : tickets.findResolvedBefore(now.minus(after))) {
            RepairTicket ticket = tickets.findById(id).orElseThrow();
            ticket.close(now);
            events.save(new RepairEvent(id, null, RepairEventKind.AUTO_CLOSED,
                    "Closed automatically: nobody reported a problem within " + after.toDays() + " days of it being marked fixed.", now));
            closed++;
        }
        return closed;
    }

    // ---- helpers ----

    private record Change(Tenancy tenancy, RepairTicket ticket, UUID userId, Instant now) {
        Change requireRole(TenancyRole role) {
            if (tenancy.member(userId).orElseThrow().getRole() != role) {
                throw new ApiException(HttpStatus.FORBIDDEN, role == TenancyRole.LANDLORD ? "Landlord only" : "Tenants only",
                        role == TenancyRole.LANDLORD ? "Only the landlord can do this." : "Only a tenant can do this.");
            }
            return this;
        }
    }

    private Change begin(UUID tenancyId, UUID ticketId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        RepairTicket ticket = tickets.findForUpdate(ticketId, tenancyId).orElseThrow(RepairService::notFound);
        return new Change(tenancy, ticket, userId, clock.instant());
    }

    private TicketDetail finish(Change c, RepairEventKind kind, String message, String headline) {
        String text = blankToNull(message);
        events.save(new RepairEvent(c.ticket.getId(), c.userId, kind, text, c.now));
        notifyOthers(c.tenancy, c.ticket, c.userId, headline, text);
        return detail(c.tenancy, c.ticket, c.userId);
    }

    private void notifyOthers(Tenancy tenancy, RepairTicket ticket, UUID actorId, String headline, String detail) {
        String link = webLinks.repairsUrl(tenancy.getId()) + "/" + ticket.getId();
        tenancy.getMembers().stream()
                .filter(m -> !m.getUserId().equals(actorId))
                .forEach(m -> users.findById(m.getUserId()).ifPresent(u -> mailer.update(u.getEmail(),
                        TenancyMapper.displayName(u), tenancy.getProperty().getNickname(), headline, detail, link)));
    }

    private TicketDetail detail(Tenancy tenancy, RepairTicket ticket, UUID viewerId) {
        Instant now = clock.instant();
        List<RepairEvent> history = events.findByTicketIdOrderByCreatedAtAsc(ticket.getId());
        List<RepairPhoto> pictures = photos.findByTicketIdOrderByReceivedAtAsc(ticket.getId());
        Set<UUID> ids = new HashSet<>();
        ids.add(ticket.getRaisedBy());
        history.forEach(e -> ids.add(e.getActorId()));
        pictures.forEach(p -> ids.add(p.getUploadedBy()));
        Map<UUID, User> people = people(new ArrayList<>(ids));
        Map<UUID, List<PhotoView>> photosByEvent = new HashMap<>();
        for (RepairPhoto p : pictures) {
            photosByEvent.computeIfAbsent(p.getEventId(), k -> new ArrayList<>()).add(new PhotoView(p.getId(),
                    links.urlFor(p.getId()), p.getSha256(), p.getReceivedAt(), name(people, p.getUploadedBy())));
        }
        List<EventView> eventViews = history.stream()
                .map(e -> new EventView(e.getId(), e.getKind(), e.getActorId() == null ? "Rentora" : name(people, e.getActorId()),
                        e.getMessage(), e.getCreatedAt(), photosByEvent.getOrDefault(e.getId(), List.of())))
                .toList();
        int comments = (int) history.stream().filter(e -> e.getKind() == RepairEventKind.COMMENT).count();

        TenancyRole role = tenancy.member(viewerId).orElseThrow().getRole();
        boolean landlord = role == TenancyRole.LANDLORD;
        boolean tenant = role == TenancyRole.TENANT;
        RepairStatus s = ticket.getStatus();
        Actions actions = new Actions(
                landlord && s == RepairStatus.OPEN,
                landlord && (s == RepairStatus.OPEN || s == RepairStatus.ACKNOWLEDGED),
                landlord && s.isWithLandlord(),
                tenant && s == RepairStatus.RESOLVED,
                tenant && s == RepairStatus.RESOLVED,
                ticket.getRaisedBy().equals(viewerId) && (s == RepairStatus.OPEN || s == RepairStatus.ACKNOWLEDGED),
                !s.isFinished());
        return new TicketDetail(summary(ticket, people, now, pictures.size(), comments), ticket.getDescription(),
                ticket.getCostPaise(), ticket.getCostBorneBy(), ticket.getAcknowledgedAt(), ticket.getResolvedAt(),
                ticket.getClosedAt(), eventViews, actions);
    }

    private TicketSummary summary(RepairTicket t, Map<UUID, User> people, Instant now, int photoCount, int comments) {
        return new TicketSummary(t.getId(), t.getNumber(), t.getTitle(), t.getCategory(), t.getUrgency(), t.getRoomName(),
                t.getStatus(), name(people, t.getRaisedBy()), t.getRaisedAt(), t.getResponseDueAt(), t.isOverdue(now),
                t.getUpdatedAt(), photoCount, comments);
    }

    private Map<UUID, User> people(List<UUID> ids) {
        return users.findAllById(ids.stream().filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }

    private static Map<UUID, Long> counts(List<Object[]> rows) {
        Map<UUID, Long> counts = new HashMap<>();
        rows.forEach(r -> counts.put((UUID) r[0], (Long) r[1]));
        return counts;
    }

    private String name(UUID userId) {
        return TenancyMapper.displayName(users.findById(userId).orElse(null));
    }

    private static String name(Map<UUID, User> people, UUID id) {
        return TenancyMapper.displayName(people.get(id));
    }

    static String label(RepairTicket ticket) {
        return "#" + ticket.getNumber() + " " + ticket.getTitle();
    }

    private static String requireText(String value, String message) {
        String text = blankToNull(value);
        if (text == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Message needed", message);
        }
        return text;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "Ticket not found", "We couldn't find that repair ticket.");
    }
}
