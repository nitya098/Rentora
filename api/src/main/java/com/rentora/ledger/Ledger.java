package com.rentora.ledger;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Double-entry books, one set per tenancy (ADR 0009).
 *
 * <p>Every money event is posted as an entry whose lines balance. Three layers keep the books honest:
 * this class refuses unbalanced entries, a deferred database trigger re-checks every entry at commit, and
 * entries and lines can never be updated or deleted. Each (kind, reference) can be posted once, so a
 * webhook delivered twice or a job that runs twice changes nothing the second time.
 */
@Service
public class Ledger {

    private final JdbcClient jdbc;
    private final Clock clock;

    public Ledger(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * Posts an entry. Returns its ID, or empty if an entry for this kind and reference already exists (in
     * which case nothing is written).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UUID> post(UUID tenancyId, EntryKind kind, UUID referenceId, LocalDate effectiveDate,
            String description, List<Line> lines) {
        return insert(tenancyId, kind, referenceId, effectiveDate, description, lines, null);
    }

    /** Posts the mirror image of an earlier entry, cancelling it out. The original stays on the books. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UUID> reverse(EntryKind originalKind, UUID referenceId, EntryKind kind, LocalDate effectiveDate,
            String description) {
        Map<String, Object> original = jdbc.sql("""
                        select id, tenancy_id from journal_entries where kind = :kind and reference_id = :ref
                        """)
                .param("kind", originalKind.name())
                .param("ref", referenceId)
                .query()
                .singleRow();
        UUID originalId = (UUID) original.get("id");
        List<Line> lines = jdbc.sql("select account, debit_paise, credit_paise from journal_lines where entry_id = :id")
                .param("id", originalId)
                .query((rs, n) -> new Line(Account.valueOf(rs.getString(1)), rs.getLong(2), rs.getLong(3)).reversed())
                .list();
        return insert((UUID) original.get("tenancy_id"), kind, referenceId, effectiveDate, description, lines, originalId);
    }

    private Optional<UUID> insert(UUID tenancyId, EntryKind kind, UUID referenceId, LocalDate effectiveDate,
            String description, List<Line> lines, UUID reverses) {
        requireBalanced(lines);
        Instant now = clock.instant();
        Optional<UUID> id = jdbc.sql("""
                        insert into journal_entries (id, tenancy_id, kind, reference_id, effective_date, description, posted_at, reverses_id)
                        values (:id, :tenancy, :kind, :ref, :date, :description, :now, :reverses)
                        on conflict (kind, reference_id) do nothing
                        returning id
                        """)
                .param("id", UUID.randomUUID())
                .param("tenancy", tenancyId)
                .param("kind", kind.name())
                .param("ref", referenceId)
                .param("date", effectiveDate)
                .param("description", description)
                .param("now", Timestamp.from(now))
                .param("reverses", reverses)
                .query(UUID.class)
                .optional();
        id.ifPresent(entryId -> {
            for (Line line : lines) {
                jdbc.sql("""
                                insert into journal_lines (id, entry_id, account, debit_paise, credit_paise)
                                values (:id, :entry, :account, :debit, :credit)
                                """)
                        .param("id", UUID.randomUUID())
                        .param("entry", entryId)
                        .param("account", line.account().name())
                        .param("debit", line.debit())
                        .param("credit", line.credit())
                        .update();
            }
        });
        return id;
    }

    static void requireBalanced(List<Line> lines) {
        long debits = lines.stream().mapToLong(Line::debit).sum();
        long credits = lines.stream().mapToLong(Line::credit).sum();
        if (lines.size() < 2 || debits != credits) {
            throw new IllegalArgumentException("Unbalanced entry: debits " + debits + ", credits " + credits);
        }
    }

    /** Balance of every account that has been used, debit-positive. */
    @Transactional(readOnly = true)
    public Map<Account, Long> balances(UUID tenancyId) {
        Map<Account, Long> balances = new EnumMap<>(Account.class);
        jdbc.sql("""
                        select l.account, sum(l.debit_paise) - sum(l.credit_paise)
                        from journal_lines l join journal_entries e on e.id = l.entry_id
                        where e.tenancy_id = :tenancy
                        group by l.account
                        """)
                .param("tenancy", tenancyId)
                .query((rs, n) -> balances.put(Account.valueOf(rs.getString(1)), rs.getLong(2)))
                .list();
        return balances;
    }

    /**
     * Re-adds the whole book from the database: total debits must equal total credits, and no single entry
     * may be out of balance.
     */
    @Transactional(readOnly = true)
    public TrialBalance trialBalance(UUID tenancyId) {
        Map<String, Object> totals = jdbc.sql("""
                        select count(distinct e.id) as entries, coalesce(sum(l.debit_paise), 0) as debits,
                               coalesce(sum(l.credit_paise), 0) as credits
                        from journal_entries e join journal_lines l on l.entry_id = e.id
                        where e.tenancy_id = :tenancy
                        """)
                .param("tenancy", tenancyId)
                .query()
                .singleRow();
        long unbalanced = jdbc.sql("""
                        select count(*) from (
                          select e.id from journal_entries e join journal_lines l on l.entry_id = e.id
                          where e.tenancy_id = :tenancy
                          group by e.id having sum(l.debit_paise) <> sum(l.credit_paise)) bad
                        """)
                .param("tenancy", tenancyId)
                .query(Long.class)
                .single();
        long debits = ((Number) totals.get("debits")).longValue();
        long credits = ((Number) totals.get("credits")).longValue();
        return new TrialBalance(((Number) totals.get("entries")).longValue(), debits, credits,
                debits == credits && unbalanced == 0, balances(tenancyId));
    }

    /** Every movement on the tenants' account, oldest first, with a running balance. */
    @Transactional(readOnly = true)
    public List<StatementRow> receivableStatement(UUID tenancyId) {
        List<StatementRow> rows = new ArrayList<>();
        long[] running = {0};
        jdbc.sql("""
                        select e.id, e.kind, e.effective_date, e.description, l.debit_paise, l.credit_paise
                        from journal_entries e join journal_lines l on l.entry_id = e.id
                        where e.tenancy_id = :tenancy and l.account = 'TENANT_RECEIVABLE'
                        order by e.effective_date, e.posted_at, e.id
                        """)
                .param("tenancy", tenancyId)
                .query((rs, n) -> {
                    long debit = rs.getLong(5);
                    long credit = rs.getLong(6);
                    running[0] += debit - credit;
                    return rows.add(new StatementRow((UUID) rs.getObject(1), EntryKind.valueOf(rs.getString(2)),
                            rs.getObject(3, LocalDate.class), rs.getString(4), debit, credit, running[0]));
                })
                .list();
        return rows;
    }

    public record TrialBalance(long entries, long totalDebits, long totalCredits, boolean balanced,
            Map<Account, Long> balances) {}

    /** {@code charged} increases what is owed, {@code paid} reduces it; {@code balance} is what's owed after. */
    public record StatementRow(UUID entryId, EntryKind kind, LocalDate date, String description, long charged,
            long paid, long balance) {}
}
