package com.rentora.rent;

import com.rentora.common.money.Money;
import com.rentora.common.web.WebLinks;
import com.rentora.ledger.Account;
import com.rentora.ledger.Ledger;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.tenancy.TenancyMember;
import com.rentora.tenancy.TenancyRepository;
import com.rentora.tenancy.TenancyRole;
import com.rentora.tenancy.TenancyStatus;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The daily rent job: creates newly due charges and emails reminders.
 *
 * <p>For each unpaid charge only the latest stage that applies is sent (3 days before, on the day, 3 and 10
 * days late), and only within a week of that stage starting, so a backlog never turns into a burst of
 * emails. A row per (charge, stage) is inserted before sending; if two servers run the job at once, only one
 * wins the insert and sends.
 */
@Service
public class RentReminders {

    private static final Logger log = LoggerFactory.getLogger(RentReminders.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    static final int SEND_WINDOW_DAYS = 7;

    private final TenancyRepository tenancies;
    private final ChargeService chargeService;
    private final Ledger ledger;
    private final UserRepository users;
    private final RentMailer mailer;
    private final WebLinks links;
    private final JdbcClient jdbc;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public RentReminders(TenancyRepository tenancies, ChargeService chargeService, Ledger ledger, UserRepository users,
            RentMailer mailer, WebLinks links, JdbcClient jdbc, TransactionTemplate transactions, Clock clock) {
        this.tenancies = tenancies;
        this.chargeService = chargeService;
        this.ledger = ledger;
        this.users = users;
        this.mailer = mailer;
        this.links = links;
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.clock = clock;
    }

    public record Result(int tenancies, int chargesCreated, int remindersSent) {}

    public Result run() {
        int created = 0;
        int sent = 0;
        List<UUID> active = tenancies.findIdsByStatus(TenancyStatus.ACTIVE);
        for (UUID id : active) {
            try {
                int[] counts = transactions.execute(status -> runFor(id));
                created += counts[0];
                sent += counts[1];
            } catch (RuntimeException e) {
                // One broken tenancy mustn't stop everyone else's reminders.
                log.error("Rent job failed for tenancy {}", id, e);
            }
        }
        log.info("Rent job: {} active tenancies, {} charges created, {} reminder emails", active.size(), created, sent);
        return new Result(active.size(), created, sent);
    }

    private int[] runFor(UUID tenancyId) {
        Tenancy tenancy = tenancies.findById(tenancyId).orElseThrow();
        int created = chargeService.ensureCharges(tenancy);
        LocalDate today = chargeService.today();
        List<RentCharge> charges = chargeService.charges(tenancyId);
        long charged = charges.stream().mapToLong(RentCharge::getAmountPaise).sum();
        long paid = charged - ledger.balances(tenancyId).getOrDefault(Account.TENANT_RECEIVABLE, 0L);

        List<String> dueLines = new ArrayList<>();
        List<String> overdueLines = new ArrayList<>();
        List<Allocation.Covered> covered = Allocation.cover(ChargeService.dues(charges), paid);
        for (int i = 0; i < charges.size(); i++) {
            RentCharge charge = charges.get(i);
            long remaining = covered.get(i).remainingPaise();
            ReminderStage stage = stageFor(charge.getDueDate(), today);
            if (remaining <= 0 || stage == null || !claim(charge.getId(), stage)) {
                continue;
            }
            String line = charge.getLabel() + ": " + Money.format(remaining) + " due " + DATE.format(charge.getDueDate());
            (stage.overdue() ? overdueLines : dueLines).add(line);
        }
        if (dueLines.isEmpty() && overdueLines.isEmpty()) {
            return new int[] {created, 0};
        }
        String nickname = tenancy.getProperty().getNickname();
        String link = links.rentUrl(tenancyId);
        int emails = 0;
        for (TenancyMember member : tenancy.getMembers()) {
            User user = users.findById(member.getUserId()).orElseThrow();
            String name = TenancyMapper.displayName(user);
            if (member.getRole() == TenancyRole.TENANT) {
                if (!overdueLines.isEmpty()) {
                    mailer.reminder(user.getEmail(), name, nickname, overdueLines, true, link);
                    emails++;
                }
                if (!dueLines.isEmpty()) {
                    mailer.reminder(user.getEmail(), name, nickname, dueLines, false, link);
                    emails++;
                }
            } else if (!overdueLines.isEmpty()) {
                mailer.overdueNotice(user.getEmail(), name, nickname, overdueLines, link);
                emails++;
            }
        }
        return new int[] {created, emails};
    }

    /** The latest stage that has started for this due date, if it started within the send window. */
    static ReminderStage stageFor(LocalDate due, LocalDate today) {
        ReminderStage latest = null;
        for (ReminderStage stage : ReminderStage.values()) {
            if (!due.plusDays(stage.offsetDays()).isAfter(today)) {
                latest = stage;
            }
        }
        if (latest == null || due.plusDays(latest.offsetDays()).plusDays(SEND_WINDOW_DAYS).isBefore(today)) {
            return null;
        }
        return latest;
    }

    /** True if this call is the one that gets to send (first insert wins). */
    private boolean claim(UUID chargeId, ReminderStage stage) {
        return jdbc.sql("""
                        insert into rent_reminders (id, charge_id, stage, sent_at)
                        values (:id, :charge, :stage, :now)
                        on conflict (charge_id, stage) do nothing
                        returning id
                        """)
                .param("id", UUID.randomUUID())
                .param("charge", chargeId)
                .param("stage", stage.name())
                .param("now", Timestamp.from(clock.instant()))
                .query(UUID.class)
                .optional()
                .isPresent();
    }
}
