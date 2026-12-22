package com.rentora.settlement;

import com.rentora.audit.AuditLog;
import com.rentora.common.money.Money;
import com.rentora.common.web.ApiException;
import com.rentora.inspection.Inspection;
import com.rentora.inspection.InspectionItem;
import com.rentora.inspection.InspectionPhoto;
import com.rentora.inspection.InspectionRepository;
import com.rentora.inspection.InspectionStatus;
import com.rentora.inspection.InspectionType;
import com.rentora.inspection.ItemChange;
import com.rentora.inspection.WebLinks;
import com.rentora.ledger.Account;
import com.rentora.ledger.EntryKind;
import com.rentora.ledger.Ledger;
import com.rentora.ledger.Line;
import com.rentora.rent.Allocation;
import com.rentora.rent.ChargeKind;
import com.rentora.rent.ChargeService;
import com.rentora.rent.PaymentMethod;
import com.rentora.rent.PaymentSettledEvent;
import com.rentora.rent.RentCharge;
import com.rentora.repair.RepairService;
import com.rentora.repair.RepairTicket;
import com.rentora.settlement.SettlementViews.Actions;
import com.rentora.settlement.SettlementViews.ClaimActions;
import com.rentora.settlement.SettlementViews.ClaimRequest;
import com.rentora.settlement.SettlementViews.ClaimView;
import com.rentora.settlement.SettlementViews.EventView;
import com.rentora.settlement.SettlementViews.ItemEvidence;
import com.rentora.settlement.SettlementViews.PhotoRef;
import com.rentora.settlement.SettlementViews.RefundRequest;
import com.rentora.settlement.SettlementViews.RefundView;
import com.rentora.settlement.SettlementViews.RepairEvidence;
import com.rentora.settlement.SettlementViews.RepairOption;
import com.rentora.settlement.SettlementViews.RespondRequest;
import com.rentora.settlement.SettlementViews.SettlementView;
import com.rentora.settlement.SettlementViews.Suggestion;
import com.rentora.settlement.SettlementViews.Totals;
import com.rentora.storage.SignedPhotoLinks;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyAccess;
import com.rentora.tenancy.TenancyEnd;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.tenancy.TenancyRepository;
import com.rentora.tenancy.TenancyRole;
import com.rentora.tenancy.TenancyStatus;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Settles the security deposit when a tenancy ends (ADR 0011).
 *
 * <p>The landlord drafts deductions with evidence and proposes them. The tenants accept or dispute each one
 * (optionally with a counter-offer); the landlord can lower or withdraw disputed ones. Once nothing is left
 * undecided (or the response deadline passes with only unanswered claims), the settlement is agreed: each
 * deduction becomes a charge, the deposit is set against everything owed, and the result is either a refund
 * to the tenants or a balance they pay through the rent page. The tenancy ends when that's done.
 */
@Service
public class SettlementService {

    static final Duration RESPONSE_PERIOD = Duration.ofDays(7);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final TenancyAccess access;
    private final TenancyRepository tenancies;
    private final SettlementRepository settlements;
    private final SettlementClaimRepository claims;
    private final SettlementRefundRepository refunds;
    private final SettlementEventRepository events;
    private final InspectionRepository inspections;
    private final RepairService repairs;
    private final ChargeService charges;
    private final Ledger ledger;
    private final TenancyEnd tenancyEnd;
    private final SignedPhotoLinks photoLinks;
    private final UserRepository users;
    private final AuditLog audit;
    private final SettlementMailer mailer;
    private final WebLinks links;
    private final EntityManager entityManager;
    private final Clock clock;

    public SettlementService(TenancyAccess access, TenancyRepository tenancies, SettlementRepository settlements,
            SettlementClaimRepository claims, SettlementRefundRepository refunds, SettlementEventRepository events,
            InspectionRepository inspections, RepairService repairs, ChargeService charges, Ledger ledger,
            TenancyEnd tenancyEnd, SignedPhotoLinks photoLinks, UserRepository users, AuditLog audit,
            SettlementMailer mailer, WebLinks links, EntityManager entityManager, Clock clock) {
        this.access = access;
        this.tenancies = tenancies;
        this.settlements = settlements;
        this.claims = claims;
        this.refunds = refunds;
        this.events = events;
        this.inspections = inspections;
        this.repairs = repairs;
        this.charges = charges;
        this.ledger = ledger;
        this.tenancyEnd = tenancyEnd;
        this.photoLinks = photoLinks;
        this.users = users;
        this.audit = audit;
        this.mailer = mailer;
        this.links = links;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    // ---- reading ----

    /** Creates newly due rent charges on the way (write transaction), like the rent page. */
    @Transactional
    public SettlementView view(UUID tenancyId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        charges.ensureCharges(tenancy);
        Optional<Settlement> found = settlements.findByTenancyId(tenancyId);
        boolean landlord = role(tenancy, userId) == TenancyRole.LANDLORD;
        if (found.isEmpty()) {
            String blocked = startBlockedReason(tenancy);
            Totals live = liveTotals(tenancy, List.of());
            return new SettlementView(false, landlord, landlord ? blocked : "Your landlord starts the deposit settlement.",
                    null, null, null, null, false, null, null, live, List.of(), null, List.of(), List.of(), List.of(),
                    new Actions(landlord && blocked == null, false, false, false, false, false, false), null);
        }
        return render(tenancy, found.get(), userId);
    }

    // ---- landlord: drafting ----

    @Transactional
    public SettlementView start(UUID tenancyId, UUID userId) {
        Tenancy tenancy = requireLandlord(tenancyId, userId);
        if (settlements.findByTenancyId(tenancyId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Already started", "The deposit settlement has already been started.");
        }
        String blocked = startBlockedReason(tenancy);
        if (blocked != null) {
            throw new ApiException(HttpStatus.CONFLICT, "Not yet", blocked);
        }
        charges.ensureCharges(tenancy);
        Instant now = clock.instant();
        Settlement settlement = settlements.save(new Settlement(tenancyId, userId, now));
        event(settlement, userId, SettlementEventKind.STARTED, null, now);
        audit.record(tenancyId, userId, "SETTLEMENT_STARTED", name(userId) + " started preparing the deposit settlement");
        return render(tenancy, settlement, userId);
    }

    @Transactional
    public SettlementView addClaim(UUID tenancyId, UUID userId, ClaimRequest request) {
        Tenancy tenancy = requireLandlord(tenancyId, userId);
        Settlement settlement = draft(tenancyId);
        validateEvidence(tenancy, request);
        int position = claims.findBySettlementIdOrderByPosition(settlement.getId()).size();
        claims.save(new SettlementClaim(settlement.getId(), position, request.kind(), request.description().strip(),
                request.amountPaise(), request.inspectionItemId(), request.repairTicketId(), clock.instant()));
        settlement.touch(clock.instant());
        return render(tenancy, settlement, userId);
    }

    @Transactional
    public SettlementView editClaim(UUID tenancyId, UUID claimId, UUID userId, ClaimRequest request) {
        Tenancy tenancy = requireLandlord(tenancyId, userId);
        Settlement settlement = draft(tenancyId);
        validateEvidence(tenancy, request);
        claim(settlement, claimId).edit(request.kind(), request.description().strip(), request.amountPaise(),
                request.inspectionItemId(), request.repairTicketId(), clock.instant());
        return render(tenancy, settlement, userId);
    }

    @Transactional
    public SettlementView deleteClaim(UUID tenancyId, UUID claimId, UUID userId) {
        Tenancy tenancy = requireLandlord(tenancyId, userId);
        Settlement settlement = draft(tenancyId);
        claims.delete(claim(settlement, claimId));
        return render(tenancy, settlement, userId);
    }

    /** Sends the deductions to the tenants. With none, there's nothing to agree: the full deposit is due back. */
    @Transactional
    public SettlementView propose(UUID tenancyId, UUID userId) {
        Tenancy tenancy = requireLandlord(tenancyId, userId);
        Settlement settlement = draft(tenancyId);
        Instant now = clock.instant();
        settlement.propose(now, now.plus(RESPONSE_PERIOD));
        List<SettlementClaim> list = claims.findBySettlementIdOrderByPosition(settlement.getId());
        long total = list.stream().mapToLong(SettlementClaim::getAmountPaise).sum();
        String summary = list.isEmpty() ? "No deductions; the whole deposit is due back"
                : list.size() + (list.size() == 1 ? " deduction" : " deductions") + " totalling " + Money.format(total);
        event(settlement, userId, SettlementEventKind.PROPOSED, summary, now);
        audit.record(tenancyId, userId, "SETTLEMENT_PROPOSED", name(userId) + " proposed the deposit settlement: " + summary);
        notify(tenancy, userId, name(userId) + " proposed the deposit settlement", summary + ". "
                + (list.isEmpty() ? "" : "Please accept or dispute each deduction by " + DATE.format(
                        LocalDate.ofInstant(settlement.getResponseDueAt(), ChargeService.INDIA)) + "; unanswered ones are then treated as accepted."));
        if (list.isEmpty()) {
            agree(tenancy, settlement, Settlement.AgreementBasis.ALL_ACCEPTED, null);
        }
        return render(tenancy, settlement, userId);
    }

    // ---- tenants: responding ----

    @Transactional
    public SettlementView respond(UUID tenancyId, UUID claimId, UUID userId, RespondRequest request) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        if (role(tenancy, userId) != TenancyRole.TENANT) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Tenants only", "Only a tenant can answer a deduction.");
        }
        Settlement settlement = proposed(tenancyId);
        SettlementClaim claim = claim(settlement, claimId);
        Instant now = clock.instant();
        String who = name(userId);
        if (request.decision() == SettlementViews.Decision.ACCEPT) {
            claim.accept(userId, now);
            event(settlement, userId, SettlementEventKind.CLAIM_ACCEPTED, label(claim), now);
            notify(tenancy, userId, who + " accepted a deduction", label(claim));
        } else {
            String reason = request.reason() == null || request.reason().isBlank() ? null : request.reason().strip();
            if (reason == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Reason needed", "Say why you dispute this deduction.");
            }
            claim.dispute(userId, reason, request.counterPaise(), now);
            String text = label(claim) + ": " + reason
                    + (request.counterPaise() == null ? "" : " (would accept " + Money.format(request.counterPaise()) + ")");
            event(settlement, userId, SettlementEventKind.CLAIM_DISPUTED, text, now);
            notify(tenancy, userId, who + " disputed a deduction", text);
        }
        settlement.touch(now);
        agreeIfDecided(tenancy, settlement, userId);
        return render(tenancy, settlement, userId);
    }

    // ---- landlord: resolving disputes ----

    @Transactional
    public SettlementView revise(UUID tenancyId, UUID claimId, UUID userId, long amountPaise, String note) {
        Tenancy tenancy = requireLandlord(tenancyId, userId);
        Settlement settlement = proposed(tenancyId);
        SettlementClaim claim = claim(settlement, claimId);
        long before = claim.getAmountPaise();
        Instant now = clock.instant();
        claim.revise(amountPaise, now);
        String text = label(claim) + ": lowered from " + Money.format(before) + " to " + Money.format(amountPaise)
                + (claim.getStatus() == ClaimStatus.ACCEPTED ? ", meeting the tenants' offer" : "")
                + (note == null || note.isBlank() ? "" : ". " + note.strip());
        event(settlement, userId, SettlementEventKind.CLAIM_REVISED, text, now);
        notify(tenancy, userId, name(userId) + " revised a deduction", text);
        settlement.touch(now);
        agreeIfDecided(tenancy, settlement, userId);
        return render(tenancy, settlement, userId);
    }

    @Transactional
    public SettlementView withdraw(UUID tenancyId, UUID claimId, UUID userId, String note) {
        Tenancy tenancy = requireLandlord(tenancyId, userId);
        Settlement settlement = proposed(tenancyId);
        SettlementClaim claim = claim(settlement, claimId);
        Instant now = clock.instant();
        claim.withdraw(now);
        String text = label(claim) + (note == null || note.isBlank() ? "" : ": " + note.strip());
        event(settlement, userId, SettlementEventKind.CLAIM_WITHDRAWN, text, now);
        notify(tenancy, userId, name(userId) + " withdrew a deduction", text);
        settlement.touch(now);
        agreeIfDecided(tenancy, settlement, userId);
        return render(tenancy, settlement, userId);
    }

    /**
     * After the deadline, deductions the tenants never answered are treated as accepted. Disputed ones must be
     * resolved first (lowered to an amount they accept, or withdrawn).
     */
    @Transactional
    public SettlementView finalizeAfterDeadline(UUID tenancyId, UUID userId) {
        Tenancy tenancy = requireLandlord(tenancyId, userId);
        Settlement settlement = proposed(tenancyId);
        Instant now = clock.instant();
        if (!settlement.responseDeadlinePassed(now)) {
            throw new ApiException(HttpStatus.CONFLICT, "Too early", "The tenants have until "
                    + DATE.format(LocalDate.ofInstant(settlement.getResponseDueAt(), ChargeService.INDIA)) + " to respond.");
        }
        List<SettlementClaim> list = claims.findBySettlementIdOrderByPosition(settlement.getId());
        long disputed = list.stream().filter(c -> c.getStatus() == ClaimStatus.DISPUTED).count();
        if (disputed > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Disputes remain", disputed + (disputed == 1 ? " deduction is" : " deductions are")
                    + " disputed. Lower each to an amount the tenants accept, or withdraw it; or download the statement for mediation.");
        }
        list.forEach(c -> c.deemAccepted(now));
        agree(tenancy, settlement, Settlement.AgreementBasis.DEADLINE_PASSED, userId);
        return render(tenancy, settlement, userId);
    }

    // ---- after agreement: refund ----

    @Transactional
    public SettlementView recordRefund(UUID tenancyId, UUID userId, RefundRequest request) {
        Tenancy tenancy = requireLandlord(tenancyId, userId);
        Settlement settlement = settlements.findByTenancyIdForUpdate(tenancyId).orElseThrow(SettlementService::notFound);
        settlement.require(SettlementStatus.AGREED, "A refund can be recorded once the settlement is agreed.");
        if (request.method() == PaymentMethod.ONLINE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Pick how it was paid", "Choose UPI, bank transfer, cash or cheque.");
        }
        if (request.paidOn().isAfter(charges.today())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Date is in the future", "The refund date can't be in the future.");
        }
        charges.lockBooks(tenancyId);
        long due = -ledger.balances(tenancyId).getOrDefault(Account.TENANT_RECEIVABLE, 0L);
        if (due <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Nothing to refund", "Nothing is owed back to the tenants.");
        }
        Instant now = clock.instant();
        String reference = request.reference() == null || request.reference().isBlank() ? null : request.reference().strip();
        SettlementRefund refund = refunds.save(new SettlementRefund(settlement.getId(), due, request.method(),
                request.paidOn(), reference, userId, now));
        ledger.post(tenancyId, EntryKind.DEPOSIT_REFUND, refund.getId(), request.paidOn(),
                "Deposit refund · " + request.method().label() + (reference == null ? "" : " · ref " + reference),
                List.of(Line.debit(Account.TENANT_RECEIVABLE, due), Line.credit(Account.LANDLORD_DIRECT, due)));
        settlement.refundSent(now);
        String text = Money.format(due) + " by " + request.method().label().toLowerCase(Locale.ROOT)
                + " on " + DATE.format(request.paidOn()) + (reference == null ? "" : " (ref " + reference + ")");
        event(settlement, userId, SettlementEventKind.REFUND_SENT, text, now);
        audit.record(tenancyId, userId, "DEPOSIT_REFUND_SENT", name(userId) + " recorded a deposit refund of " + text);
        notify(tenancy, userId, name(userId) + " says the deposit refund was paid", text
                + ". Please confirm once it reaches you, or tell them if it doesn't.");
        return render(tenancy, settlement, userId);
    }

    @Transactional
    public SettlementView confirmRefund(UUID tenancyId, UUID userId) {
        Tenancy tenancy = requireTenant(tenancyId, userId);
        Settlement settlement = settlements.findByTenancyIdForUpdate(tenancyId).orElseThrow(SettlementService::notFound);
        settlement.require(SettlementStatus.REFUND_SENT, "There's no refund waiting for confirmation.");
        SettlementRefund refund = latestRefund(settlement).orElseThrow();
        Instant now = clock.instant();
        refund.decide(RefundStatus.CONFIRMED, userId, null, now);
        event(settlement, userId, SettlementEventKind.REFUND_CONFIRMED, Money.format(refund.getAmountPaise()) + " received", now);
        audit.record(tenancyId, userId, "DEPOSIT_REFUND_CONFIRMED", name(userId) + " confirmed receiving the deposit refund of "
                + Money.format(refund.getAmountPaise()));
        finish(tenancy, settlement, userId);
        return render(tenancy, settlement, userId);
    }

    @Transactional
    public SettlementView refundNotReceived(UUID tenancyId, UUID userId, String reason) {
        Tenancy tenancy = requireTenant(tenancyId, userId);
        Settlement settlement = settlements.findByTenancyIdForUpdate(tenancyId).orElseThrow(SettlementService::notFound);
        settlement.require(SettlementStatus.REFUND_SENT, "There's no refund waiting for confirmation.");
        String why = reason == null || reason.isBlank() ? null : reason.strip();
        if (why == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Reason needed", "Say what you checked, e.g. \"Nothing in my bank account as of today\".");
        }
        SettlementRefund refund = latestRefund(settlement).orElseThrow();
        Instant now = clock.instant();
        refund.decide(RefundStatus.NOT_RECEIVED, userId, why, now);
        charges.lockBooks(tenancyId);
        ledger.reverse(EntryKind.DEPOSIT_REFUND, refund.getId(), EntryKind.REFUND_REVERSAL, charges.today(),
                "Deposit refund not received: " + why);
        settlement.refundNotReceived(now);
        event(settlement, userId, SettlementEventKind.REFUND_NOT_RECEIVED, why, now);
        audit.record(tenancyId, userId, "DEPOSIT_REFUND_NOT_RECEIVED", name(userId) + " reported the deposit refund was not received: " + why);
        notify(tenancy, userId, name(userId) + " says the deposit refund hasn't arrived", why);
        return render(tenancy, settlement, userId);
    }

    /** When tenants owed a balance after the deposit, paying it off finishes the settlement. */
    @EventListener
    public void onPaymentSettled(PaymentSettledEvent event) {
        settlements.findByTenancyIdForUpdate(event.tenancyId())
                .filter(s -> s.getStatus() == SettlementStatus.AGREED)
                .filter(s -> ledger.balances(event.tenancyId()).getOrDefault(Account.TENANT_RECEIVABLE, 0L) == 0)
                .ifPresent(s -> finish(tenancies.findById(event.tenancyId()).orElseThrow(), s, null));
    }

    // ---- agreement ----

    private void agreeIfDecided(Tenancy tenancy, Settlement settlement, UUID actorId) {
        if (claims.findBySettlementIdOrderByPosition(settlement.getId()).stream().allMatch(c -> c.getStatus().isSettled())) {
            agree(tenancy, settlement, Settlement.AgreementBasis.ALL_ACCEPTED, actorId);
        }
    }

    /**
     * Posts the agreed result: each agreed deduction becomes a charge to the tenants, then the deposit is set
     * against everything they owe. What's left is a refund (they're owed) or a balance (they owe).
     */
    private void agree(Tenancy tenancy, Settlement settlement, Settlement.AgreementBasis basis, UUID actorId) {
        UUID tenancyId = tenancy.getId();
        charges.lockBooks(tenancyId);
        charges.ensureCharges(tenancy);
        // Claim changes must reach the database before the settlement is marked agreed (claims freeze then).
        entityManager.flush();
        List<SettlementClaim> list = claims.findBySettlementIdOrderByPosition(settlement.getId());
        Map<Account, Long> balances = ledger.balances(tenancyId);
        long deposit = Math.max(0, -balances.getOrDefault(Account.DEPOSIT_LIABILITY, 0L));
        long owed = balances.getOrDefault(Account.TENANT_RECEIVABLE, 0L);
        long deductions = list.stream().filter(c -> c.getStatus().isAgreed()).mapToLong(SettlementClaim::getAmountPaise).sum();
        long net = deposit - owed - deductions;
        Instant now = clock.instant();
        for (SettlementClaim c : list) {
            if (c.getStatus().isAgreed()) {
                charges.addDeduction(tenancyId, c.getId(), truncate("Deduction · " + c.getKind().label() + ": " + c.getDescription(), 80),
                        c.getAmountPaise());
            }
        }
        if (deposit > 0) {
            ledger.post(tenancyId, EntryKind.DEPOSIT_APPLIED, settlement.getId(), charges.today(),
                    "Security deposit applied at settlement",
                    List.of(Line.debit(Account.DEPOSIT_LIABILITY, deposit), Line.credit(Account.TENANT_RECEIVABLE, deposit)));
        }
        Settlement.Totals totals = new Settlement.Totals(deposit, owed, deductions, net);
        settlement.agree(basis, totals, SettlementFingerprint.of(settlement, basis, totals, now, list), now);
        String result = net > 0 ? Money.format(net) + " to be refunded to the tenants"
                : net < 0 ? "the tenants owe " + Money.format(-net) + " after the deposit" : "nothing left to pay either way";
        String text = "Deductions " + Money.format(deductions) + "; " + result
                + (basis == Settlement.AgreementBasis.DEADLINE_PASSED ? " (unanswered deductions treated as accepted after the deadline)" : "");
        event(settlement, actorId, SettlementEventKind.AGREED, text, now);
        audit.record(tenancyId, actorId, "SETTLEMENT_AGREED", "Deposit settlement agreed: " + text);
        notify(tenancy, null, "The deposit settlement is agreed", text + (net < 0 ? ". The balance can be paid from the Rent tab." : "."));
        if (net == 0) {
            finish(tenancy, settlement, actorId);
        }
    }

    /** Nothing more to pay: the settlement is complete and the tenancy ends. */
    private void finish(Tenancy tenancy, Settlement settlement, UUID actorId) {
        Instant now = clock.instant();
        settlement.settle(now);
        tenancy.end(now);
        event(settlement, actorId, SettlementEventKind.SETTLED, "Deposit settled; the tenancy has ended", now);
        audit.record(tenancy.getId(), actorId, "TENANCY_ENDED", "The deposit is settled and the tenancy has ended");
        notify(tenancy, null, "The deposit is settled and the tenancy has ended", "Everything stays available to both of you, read-only.");
    }

    // ---- rendering ----

    private SettlementView render(Tenancy tenancy, Settlement settlement, UUID viewerId) {
        Instant now = clock.instant();
        boolean landlord = role(tenancy, viewerId) == TenancyRole.LANDLORD;
        boolean tenant = role(tenancy, viewerId) == TenancyRole.TENANT;
        SettlementStatus status = settlement.getStatus();
        boolean visible = landlord || status != SettlementStatus.DRAFT;
        List<SettlementClaim> list = visible ? claims.findBySettlementIdOrderByPosition(settlement.getId()) : List.of();
        List<SettlementEvent> history = visible ? events.findBySettlementIdOrderByCreatedAtAsc(settlement.getId()) : List.of();
        Optional<SettlementRefund> refund = latestRefund(settlement);

        Set<UUID> people = new HashSet<>();
        list.forEach(c -> people.add(c.getRespondedBy()));
        history.forEach(e -> people.add(e.getActorId()));
        Map<UUID, User> names = users.findAllById(people.stream().filter(Objects::nonNull).toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        Evidence evidence = evidence(tenancy);
        List<ClaimView> claimViews = list.stream().map(c -> new ClaimView(c.getId(), c.getPosition(), c.getKind(),
                c.getDescription(), c.getOriginalPaise(), c.getAmountPaise(), c.getStatus(), c.getResponseReason(),
                c.getCounterPaise(), c.getRespondedBy() == null ? null : TenancyMapper.displayName(names.get(c.getRespondedBy())),
                c.getRespondedAt(), evidence.item(c.getInspectionItemId()), evidence.repair(c.getRepairTicketId()),
                new ClaimActions(
                        landlord && status == SettlementStatus.DRAFT,
                        tenant && status == SettlementStatus.PROPOSED && c.getStatus() == ClaimStatus.PENDING,
                        landlord && status == SettlementStatus.PROPOSED && (c.getStatus() == ClaimStatus.PENDING || c.getStatus() == ClaimStatus.DISPUTED),
                        landlord && status == SettlementStatus.PROPOSED && !c.getStatus().isSettled())))
                .toList();

        Settlement.Totals frozen = settlement.frozenTotals();
        Totals totals = frozen != null
                ? new Totals(frozen.deposit(), depositPaid(tenancy, frozen.deposit()), frozen.owedBefore(), frozen.deductions(),
                        frozen.net(), true)
                : liveTotals(tenancy, list);

        Set<UUID> claimed = list.stream().map(SettlementClaim::getInspectionItemId).filter(Objects::nonNull).collect(Collectors.toSet());
        List<Suggestion> suggestions = landlord && status == SettlementStatus.DRAFT
                ? evidence.worse().stream().filter(i -> !claimed.contains(i.itemId()))
                        .map(i -> new Suggestion(i.itemId(), i.name(), i.roomName(), i.before(), i.after())).toList()
                : List.of();
        List<RepairOption> repairOptions = landlord && status == SettlementStatus.DRAFT
                ? evidence.tickets().values().stream()
                        .map(t -> new RepairOption(t.getId(), t.getNumber(), t.getTitle(), t.getCostPaise(), t.getCostBorneBy()))
                        .sorted(java.util.Comparator.comparingInt(RepairOption::number))
                        .toList()
                : List.of();

        boolean deadlinePassed = settlement.responseDeadlinePassed(now);
        long owedNow = ledger.balances(tenancy.getId()).getOrDefault(Account.TENANT_RECEIVABLE, 0L);
        Actions actions = new Actions(false,
                landlord && status == SettlementStatus.DRAFT,
                landlord && status == SettlementStatus.DRAFT,
                landlord && status == SettlementStatus.PROPOSED && deadlinePassed,
                landlord && status == SettlementStatus.AGREED && owedNow < 0,
                tenant && status == SettlementStatus.REFUND_SENT,
                tenant && status == SettlementStatus.REFUND_SENT);
        return new SettlementView(true, landlord, status == SettlementStatus.DRAFT && !landlord
                        ? "Your landlord is preparing the deposit settlement. You'll be emailed when it's ready to review." : null,
                status, settlement.getCreatedAt(), settlement.getProposedAt(), settlement.getResponseDueAt(), deadlinePassed,
                settlement.getAgreedAt(), settlement.getAgreementBasis(), totals, claimViews,
                refund.map(r -> new RefundView(r.getId(), r.getAmountPaise(), r.getMethod(), r.getPaidOn(), r.getReference(),
                        r.getRecordedAt(), r.getStatus(), r.getDecisionReason())).orElse(null),
                history.stream().map(e -> new EventView(e.getKind(),
                        e.getActorId() == null ? "Rentora" : TenancyMapper.displayName(names.get(e.getActorId())),
                        e.getMessage(), e.getCreatedAt())).toList(),
                suggestions, repairOptions, actions, settlement.getRecordHash());
    }

    /** Live totals before agreement: deposit − owed − (claims not withdrawn). */
    private Totals liveTotals(Tenancy tenancy, List<SettlementClaim> list) {
        Map<Account, Long> balances = ledger.balances(tenancy.getId());
        long deposit = Math.max(0, -balances.getOrDefault(Account.DEPOSIT_LIABILITY, 0L));
        long owed = balances.getOrDefault(Account.TENANT_RECEIVABLE, 0L);
        long deductions = list.stream().filter(c -> c.getStatus() != ClaimStatus.WITHDRAWN).mapToLong(SettlementClaim::getAmountPaise).sum();
        return new Totals(deposit, depositPaid(tenancy, deposit), owed, deductions, deposit - owed - deductions, false);
    }

    /**
     * How much of the deposit was actually paid: real payments (not settlement entries), applied oldest charge
     * first, as on the rent page.
     */
    private long depositPaid(Tenancy tenancy, long deposit) {
        long payments = ledger.receivableStatement(tenancy.getId()).stream()
                .mapToLong(r -> switch (r.kind()) {
                    case ONLINE_PAYMENT, OFFLINE_PAYMENT -> r.paid();
                    case PAYMENT_VOID -> -r.charged();
                    default -> 0;
                })
                .sum();
        List<RentCharge> all = charges.charges(tenancy.getId()).stream()
                .filter(c -> c.getKind() != ChargeKind.DEDUCTION)
                .toList();
        List<Allocation.Covered> covered = Allocation.cover(
                all.stream().map(c -> new Allocation.Due(c.getId(), c.getLabel(), c.getAmountPaise())).toList(), payments);
        long paid = 0;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).getKind() == ChargeKind.DEPOSIT) {
                paid += covered.get(i).paidPaise();
            }
        }
        return paid;
    }

    private record Evidence(Map<UUID, ItemEvidence> items, List<ItemEvidence> worse, Map<UUID, RepairTicket> tickets) {
        ItemEvidence item(UUID id) {
            return id == null ? null : items.get(id);
        }

        RepairEvidence repair(UUID id) {
            RepairTicket t = id == null ? null : tickets.get(id);
            return t == null ? null : new RepairEvidence(t.getId(), t.getNumber(), t.getTitle(), t.getStatus(), t.getCostPaise(),
                    t.getCostBorneBy());
        }
    }

    /** Move-out items (with their move-in counterparts) and repair tickets that claims can point at. */
    Evidence evidence(Tenancy tenancy) {
        Map<UUID, ItemEvidence> items = new HashMap<>();
        Optional<Inspection> moveOut = inspections.findByTenancyIdAndType(tenancy.getId(), InspectionType.MOVE_OUT);
        Map<UUID, InspectionItem> baseline = inspections.findByTenancyIdAndType(tenancy.getId(), InspectionType.MOVE_IN)
                .map(i -> i.getItems().stream().collect(Collectors.toMap(InspectionItem::getId, Function.identity())))
                .orElse(Map.of());
        moveOut.ifPresent(inspection -> inspection.getItems().forEach(item -> {
            InspectionItem before = item.getBaselineItemId() == null ? null : baseline.get(item.getBaselineItemId());
            items.put(item.getId(), new ItemEvidence(item.getId(), item.getName(), item.getRoomName(),
                    before == null ? null : before.getCondition(), item.getCondition(),
                    ItemChange.between(before == null ? null : before.getCondition(), item.getCondition()),
                    before == null ? null : before.getNote(), item.getNote(),
                    before == null ? List.of() : photos(before.getPhotos()), photos(item.getPhotos())));
        }));
        List<ItemEvidence> worse = items.values().stream()
                .filter(i -> i.change() == ItemChange.WORSE)
                .sorted(java.util.Comparator.comparing(ItemEvidence::roomName).thenComparing(ItemEvidence::name))
                .toList();
        Map<UUID, RepairTicket> tickets = repairs.ticketsOf(tenancy.getId()).stream()
                .collect(Collectors.toMap(RepairTicket::getId, Function.identity()));
        return new Evidence(items, worse, tickets);
    }

    private List<PhotoRef> photos(List<InspectionPhoto> photos) {
        return photos.stream().map(p -> new PhotoRef(p.getId(), photoLinks.urlFor(p.getId()))).toList();
    }

    // ---- helpers ----

    /** Null when the landlord may start; otherwise why not. */
    private String startBlockedReason(Tenancy tenancy) {
        if (tenancy.getStatus() != TenancyStatus.ACTIVE) {
            return tenancy.getStatus() == TenancyStatus.ENDED ? "This tenancy has ended." : "The tenancy isn't active.";
        }
        boolean moveOutLocked = inspections.findByTenancyIdAndType(tenancy.getId(), InspectionType.MOVE_OUT)
                .map(i -> i.getStatus() == InspectionStatus.LOCKED)
                .orElse(false);
        LocalDate lastDay = tenancyEnd.lastDay(tenancy);
        if (moveOutLocked || (lastDay != null && charges.today().isAfter(lastDay))) {
            return null;
        }
        return "The settlement opens once the move-out inspection is signed and locked"
                + (lastDay == null ? "." : ", or after the last day (" + DATE.format(lastDay) + ").");
    }

    private void validateEvidence(Tenancy tenancy, ClaimRequest request) {
        if (request.inspectionItemId() == null && request.repairTicketId() == null) {
            return;
        }
        Evidence evidence = evidence(tenancy);
        if (request.inspectionItemId() != null && !evidence.items().containsKey(request.inspectionItemId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown item", "Link an item from this tenancy's move-out inspection.");
        }
        if (request.repairTicketId() != null && !evidence.tickets().containsKey(request.repairTicketId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown repair", "Link a repair ticket from this tenancy.");
        }
    }

    private Tenancy requireLandlord(UUID tenancyId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        if (role(tenancy, userId) != TenancyRole.LANDLORD) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Landlord only", "Only the landlord can do this.");
        }
        return tenancy;
    }

    private Tenancy requireTenant(UUID tenancyId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        if (role(tenancy, userId) != TenancyRole.TENANT) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Tenants only", "Only a tenant can do this.");
        }
        return tenancy;
    }

    private Settlement draft(UUID tenancyId) {
        Settlement settlement = settlements.findByTenancyIdForUpdate(tenancyId).orElseThrow(SettlementService::notFound);
        settlement.require(SettlementStatus.DRAFT, "Deductions can only be changed before they're sent to the tenants.");
        return settlement;
    }

    private Settlement proposed(UUID tenancyId) {
        Settlement settlement = settlements.findByTenancyIdForUpdate(tenancyId).orElseThrow(SettlementService::notFound);
        settlement.require(SettlementStatus.PROPOSED, "The settlement isn't waiting for answers.");
        return settlement;
    }

    private SettlementClaim claim(Settlement settlement, UUID claimId) {
        return claims.findById(claimId)
                .filter(c -> c.getSettlementId().equals(settlement.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Deduction not found", "We couldn't find that deduction."));
    }

    private Optional<SettlementRefund> latestRefund(Settlement settlement) {
        return refunds.findBySettlementIdOrderByRecordedAtDesc(settlement.getId()).stream().findFirst();
    }

    private void event(Settlement settlement, UUID actorId, SettlementEventKind kind, String message, Instant now) {
        events.save(new SettlementEvent(settlement.getId(), actorId, kind, message == null ? null : truncate(message, 1000), now));
    }

    /** Emails everyone except the person who acted. */
    private void notify(Tenancy tenancy, UUID actorId, String headline, String detail) {
        String link = links.settlementUrl(tenancy.getId());
        tenancy.getMembers().stream()
                .filter(m -> !m.getUserId().equals(actorId))
                .forEach(m -> users.findById(m.getUserId()).ifPresent(u -> mailer.update(u.getEmail(), TenancyMapper.displayName(u),
                        tenancy.getProperty().getNickname(), headline, detail, link)));
    }

    private static TenancyRole role(Tenancy tenancy, UUID userId) {
        return tenancy.member(userId).orElseThrow().getRole();
    }

    private String name(UUID userId) {
        return TenancyMapper.displayName(users.findById(userId).orElse(null));
    }

    static String label(SettlementClaim claim) {
        return claim.getKind().label() + ": " + claim.getDescription() + " (" + Money.format(claim.getAmountPaise()) + ")";
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "No settlement", "The deposit settlement hasn't been started.");
    }
}
