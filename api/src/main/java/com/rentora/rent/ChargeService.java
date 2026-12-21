package com.rentora.rent;

import com.rentora.ledger.Account;
import com.rentora.ledger.EntryKind;
import com.rentora.ledger.Ledger;
import com.rentora.ledger.Line;
import com.rentora.rent.RentSchedule.PlannedCharge;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyStatus;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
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

    private final RentChargeRepository charges;
    private final Ledger ledger;
    private final JdbcClient jdbc;
    private final Clock clock;

    public ChargeService(RentChargeRepository charges, Ledger ledger, JdbcClient jdbc, Clock clock) {
        this.charges = charges;
        this.ledger = ledger;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), INDIA);
    }

    /** Creates any charges that are due by now plus the look-ahead. Returns how many were created. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int ensureCharges(Tenancy tenancy) {
        if (tenancy.getStatus() != TenancyStatus.ACTIVE) {
            return 0;
        }
        List<PlannedCharge> planned = RentSchedule.plan(tenancy.terms(), today().plusDays(LOOKAHEAD_DAYS));
        Set<String> existing = new HashSet<>();
        for (RentCharge c : charges.findForTenancy(tenancy.getId())) {
            existing.add(key(c.getKind(), c.getPeriod()));
        }
        List<PlannedCharge> missing = planned.stream().filter(p -> !existing.contains(key(p.kind(), p.period()))).toList();
        if (missing.isEmpty()) {
            return 0;
        }
        TenancyBooks.lock(jdbc, tenancy.getId());
        int created = 0;
        for (PlannedCharge p : missing) {
            UUID id = jdbc.sql("""
                            insert into rent_charges (id, tenancy_id, kind, period, due_date, amount_paise, label, created_at)
                            values (:id, :tenancy, :kind, :period, :due, :amount, :label, :now)
                            on conflict do nothing
                            returning id
                            """)
                    .param("id", UUID.randomUUID())
                    .param("tenancy", tenancy.getId())
                    .param("kind", p.kind().name())
                    .param("period", p.period())
                    .param("due", p.dueDate())
                    .param("amount", p.amountPaise())
                    .param("label", p.label())
                    .param("now", Timestamp.from(clock.instant()))
                    .query(UUID.class)
                    .optional()
                    .orElse(null);
            if (id == null) {
                continue; // another request created it a moment ago
            }
            Account credit = p.kind() == ChargeKind.DEPOSIT ? Account.DEPOSIT_LIABILITY : Account.RENT_INCOME;
            ledger.post(tenancy.getId(), p.kind() == ChargeKind.DEPOSIT ? EntryKind.DEPOSIT_CHARGE : EntryKind.RENT_CHARGE,
                    id, p.dueDate(), p.label(),
                    List.of(Line.debit(Account.TENANT_RECEIVABLE, p.amountPaise()), Line.credit(credit, p.amountPaise())));
            created++;
        }
        return created;
    }

    /** All charges in the order payments are applied to them. */
    @Transactional(readOnly = true)
    public List<RentCharge> charges(UUID tenancyId) {
        return charges.findForTenancy(tenancyId);
    }

    static List<Allocation.Due> dues(List<RentCharge> charges) {
        return charges.stream().map(c -> new Allocation.Due(c.getId(), c.getLabel(), c.getAmountPaise())).toList();
    }

    private static String key(ChargeKind kind, String period) {
        return kind + ":" + period;
    }
}
