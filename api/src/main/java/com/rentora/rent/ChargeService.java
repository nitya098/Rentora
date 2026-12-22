package com.rentora.rent;

import com.rentora.ledger.Account;
import com.rentora.ledger.EntryKind;
import com.rentora.ledger.Ledger;
import com.rentora.ledger.Line;
import com.rentora.rent.RentSchedule.PlannedCharge;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyEnd;
import com.rentora.tenancy.TenancyTerms;
import com.rentora.tenancy.TenancyStatus;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Turns the agreed terms into charges, and posts each new charge to the ledger. Safe to call on every
 * read and from the daily job: a charge that exists already is skipped.
 */
@Service
public class ChargeService {

    /** Rent dates are Indian calendar dates. */
    public static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    /** Charges appear this many days before they're due, so the next one is always visible. */
    static final int LOOKAHEAD_DAYS = 31;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final RentChargeRepository charges;
    private final Ledger ledger;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final TenancyEnd tenancyEnd;

    public ChargeService(RentChargeRepository charges, Ledger ledger, JdbcClient jdbc, Clock clock, TenancyEnd tenancyEnd) {
        this.tenancyEnd = tenancyEnd;
        this.charges = charges;
        this.ledger = ledger;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), INDIA);
    }

    /**
     * Creates any charges due by now plus the look-ahead, and adjusts months already charged if the
     * tenancy's end has moved (notice given or withdrawn). Returns how many rows were added.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int ensureCharges(Tenancy tenancy) {
        if (tenancy.getStatus() != TenancyStatus.ACTIVE) {
            return 0;
        }
        if (work(tenancy).isEmpty()) {
            return 0;
        }
        // Something to do: take the books lock and work it out again, so concurrent requests can't both act.
        TenancyBooks.lock(jdbc, tenancy.getId());
        Work work = work(tenancy);
        int created = 0;
        for (PlannedCharge p : work.missing()) {
            UUID id = insert(tenancy.getId(), p.kind(), p.period(), p.dueDate(), p.amountPaise(), p.label());
            if (id == null) {
                continue; // another request created it a moment ago
            }
            Account credit = p.kind() == ChargeKind.DEPOSIT ? Account.DEPOSIT_LIABILITY : Account.RENT_INCOME;
            ledger.post(tenancy.getId(), p.kind() == ChargeKind.DEPOSIT ? EntryKind.DEPOSIT_CHARGE : EntryKind.RENT_CHARGE,
                    id, p.dueDate(), p.label(),
                    List.of(Line.debit(Account.TENANT_RECEIVABLE, p.amountPaise()), Line.credit(credit, p.amountPaise())));
            created++;
        }
        LocalDate today = today();
        for (Adjustment a : work.adjustments()) {
            UUID id = insert(tenancy.getId(), ChargeKind.RENT_ADJUSTMENT, a.period(), today, a.amountPaise(), a.label());
            long amount = Math.abs(a.amountPaise());
            List<Line> lines = a.amountPaise() < 0
                    ? List.of(Line.debit(Account.RENT_INCOME, amount), Line.credit(Account.TENANT_RECEIVABLE, amount))
                    : List.of(Line.debit(Account.TENANT_RECEIVABLE, amount), Line.credit(Account.RENT_INCOME, amount));
            ledger.post(tenancy.getId(), EntryKind.RENT_ADJUSTMENT, id, today, a.description(), lines);
            created++;
        }
        return created;
    }

    /** Serialises money changes within a tenancy until the transaction ends (see {@link TenancyBooks}). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockBooks(UUID tenancyId) {
        TenancyBooks.lock(jdbc, tenancyId);
    }

    /** Charges an agreed settlement deduction to the tenants. Call with the books locked. */
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID addDeduction(UUID tenancyId, UUID referenceId, String label, long amountPaise) {
        LocalDate today = today();
        UUID id = insert(tenancyId, ChargeKind.DEDUCTION, null, today, amountPaise, label);
        ledger.post(tenancyId, EntryKind.DEDUCTION_CHARGE, id, today, label,
                List.of(Line.debit(Account.TENANT_RECEIVABLE, amountPaise), Line.credit(Account.DEDUCTIONS, amountPaise)));
        return id;
    }

    private record Adjustment(String period, long amountPaise, String label, String description) {}

    private record Work(List<PlannedCharge> missing, List<Adjustment> adjustments) {
        boolean isEmpty() {
            return missing.isEmpty() && adjustments.isEmpty();
        }
    }

    /** Compares what the (effective) terms say is owed with what has been charged. */
    private Work work(Tenancy tenancy) {
        TenancyTerms terms = tenancyEnd.effectiveTerms(tenancy);
        List<PlannedCharge> planned = RentSchedule.plan(terms, today().plusDays(LOOKAHEAD_DAYS));
        List<RentCharge> existing = charges.findForTenancy(tenancy.getId());

        Set<String> keys = new HashSet<>();
        Map<String, Long> netByPeriod = new HashMap<>();
        for (RentCharge c : existing) {
            if (c.getKind() != ChargeKind.RENT_ADJUSTMENT) {
                keys.add(key(c.getKind(), c.getPeriod()));
            }
            if (c.getKind() == ChargeKind.RENT || c.getKind() == ChargeKind.RENT_ADJUSTMENT) {
                netByPeriod.merge(c.getPeriod(), c.getAmountPaise(), Long::sum);
            }
        }
        List<PlannedCharge> missing = planned.stream().filter(p -> !keys.contains(key(p.kind(), p.period()))).toList();

        Map<String, PlannedCharge> plannedRent = new HashMap<>();
        planned.stream().filter(p -> p.kind() == ChargeKind.RENT).forEach(p -> plannedRent.put(p.period(), p));
        List<Adjustment> adjustments = new ArrayList<>();
        for (RentCharge c : existing) {
            if (c.getKind() != ChargeKind.RENT) {
                continue;
            }
            PlannedCharge target = plannedRent.get(c.getPeriod());
            long diff = (target == null ? 0 : target.amountPaise()) - netByPeriod.get(c.getPeriod());
            if (diff == 0) {
                continue;
            }
            String label = target == null ? c.getLabel() + " (cancelled)" : target.label();
            String why = terms.endDate() == null
                    ? "notice withdrawn"
                    : "tenancy ends " + DATE.format(terms.endDate());
            adjustments.add(new Adjustment(c.getPeriod(), diff, label, "Adjustment · " + label + " (" + why + ")"));
        }
        return new Work(missing, adjustments);
    }

    private UUID insert(UUID tenancyId, ChargeKind kind, String period, LocalDate due, long amount, String label) {
        return jdbc.sql("""
                        insert into rent_charges (id, tenancy_id, kind, period, due_date, amount_paise, label, created_at)
                        values (:id, :tenancy, :kind, :period, :due, :amount, :label, :now)
                        on conflict do nothing
                        returning id
                        """)
                .param("id", UUID.randomUUID())
                .param("tenancy", tenancyId)
                .param("kind", kind.name())
                .param("period", period)
                .param("due", due)
                .param("amount", amount)
                .param("label", label)
                .param("now", Timestamp.from(clock.instant()))
                .query(UUID.class)
                .optional()
                .orElse(null);
    }

    /**
     * What's owed, in the order payments are applied: the deposit and each month's rent, with any
     * adjustments folded into their month. A month adjusted to nothing is left out.
     */
    @Transactional(readOnly = true)
    public List<RentCharge> charges(UUID tenancyId) {
        List<RentCharge> raw = charges.findForTenancy(tenancyId);
        Map<String, List<RentCharge>> adjustments = new HashMap<>();
        raw.stream().filter(c -> c.getKind() == ChargeKind.RENT_ADJUSTMENT)
                .forEach(c -> adjustments.computeIfAbsent(c.getPeriod(), k -> new ArrayList<>()).add(c));
        List<RentCharge> result = new ArrayList<>();
        for (RentCharge c : raw) {
            if (c.getKind() == ChargeKind.RENT_ADJUSTMENT) {
                continue;
            }
            List<RentCharge> adj = c.getKind() == ChargeKind.RENT ? adjustments.get(c.getPeriod()) : null;
            if (adj == null) {
                result.add(c);
                continue;
            }
            long net = c.getAmountPaise() + adj.stream().mapToLong(RentCharge::getAmountPaise).sum();
            if (net > 0) {
                result.add(c.mergedWith(net, adj.get(adj.size() - 1).getLabel()));
            }
        }
        return result;
    }

    static List<Allocation.Due> dues(List<RentCharge> charges) {
        return charges.stream().map(c -> new Allocation.Due(c.getId(), c.getLabel(), c.getAmountPaise())).toList();
    }

    private static String key(ChargeKind kind, String period) {
        return kind + ":" + period;
    }
}
