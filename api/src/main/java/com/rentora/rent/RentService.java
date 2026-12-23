package com.rentora.rent;

import com.rentora.demo.Sandboxes;
import com.rentora.ledger.Account;
import com.rentora.ledger.Ledger;
import com.rentora.ledger.Ledger.TrialBalance;
import com.rentora.rent.RentViews.ChargeStatus;
import com.rentora.rent.RentViews.ChargeView;
import com.rentora.rent.RentViews.LedgerCheck;
import com.rentora.rent.RentViews.Party;
import com.rentora.rent.RentViews.PaymentView;
import com.rentora.rent.RentViews.Permissions;
import com.rentora.rent.RentViews.RentOverview;
import com.rentora.rent.RentViews.StatementRowView;
import com.rentora.rent.RentViews.Totals;
import com.rentora.rent.gateway.GatewayMode;
import com.rentora.rent.gateway.PaymentGateway;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyAccess;
import com.rentora.tenancy.TenancyEnd;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.tenancy.TenancyMember;
import com.rentora.tenancy.TenancyRole;
import com.rentora.tenancy.TenancyStatus;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The rent page: totals, charges with their paid state, payments, the statement and a ledger check. */
@Service
public class RentService {

    private final TenancyAccess access;
    private final ChargeService chargeService;
    private final PaymentRepository payments;
    private final ReceiptRepository receipts;
    private final Ledger ledger;
    private final PaymentGateway gateway;
    private final UserRepository users;
    private final TenancyEnd tenancyEnd;

    private final Sandboxes sandboxes;


    public RentService(TenancyAccess access, ChargeService chargeService, PaymentRepository payments,
            ReceiptRepository receipts, Ledger ledger, PaymentGateway gateway, UserRepository users, TenancyEnd tenancyEnd, Sandboxes sandboxes) {

        this.sandboxes = sandboxes;
        this.tenancyEnd = tenancyEnd;
        this.access = access;
        this.chargeService = chargeService;
        this.payments = payments;
        this.receipts = receipts;
        this.ledger = ledger;
        this.gateway = gateway;
        this.users = users;
    }

    @Transactional
    public RentOverview overview(UUID tenancyId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        TenancyRole myRole = tenancy.member(userId).orElseThrow().getRole();
        boolean active = tenancy.getStatus() == TenancyStatus.ACTIVE;
        chargeService.ensureCharges(tenancy);

        LocalDate today = chargeService.today();
        List<RentCharge> charges = chargeService.charges(tenancyId);
        TrialBalance books = ledger.trialBalance(tenancyId);
        long receivable = books.balances().getOrDefault(Account.TENANT_RECEIVABLE, 0L);
        long charged = charges.stream().mapToLong(RentCharge::getAmountPaise).sum();
        long paid = charged - receivable;

        List<ChargeView> chargeViews = new ArrayList<>();
        long dueNow = 0;
        long depositHeld = 0;
        ChargeView nextDue = null;
        for (Allocation.Covered covered : Allocation.cover(ChargeService.dues(charges), paid)) {
            RentCharge charge = charges.get(chargeViews.size());
            ChargeView view = new ChargeView(charge.getId(), charge.getKind(), charge.getLabel(), charge.getPeriod(),
                    charge.getDueDate(), charge.getAmountPaise(), covered.paidPaise(), covered.remainingPaise(),
                    status(charge.getDueDate(), covered, today));
            chargeViews.add(view);
            if (!charge.getDueDate().isAfter(today)) {
                dueNow += covered.remainingPaise();
            }
            if (charge.getKind() == ChargeKind.DEPOSIT) {
                depositHeld += covered.paidPaise();
            }
            if (nextDue == null && covered.remainingPaise() > 0) {
                nextDue = view;
            }
        }
        Collections.reverse(chargeViews);

        List<Payment> all = payments.findForTenancy(tenancyId).stream()
                .filter(p -> p.getStatus() != PaymentStatus.CREATED)
                .toList();
        Map<UUID, String> receiptNumbers = receipts.findByTenancyId(tenancyId).stream()
                .collect(Collectors.toMap(Receipt::getPaymentId, Receipt::getNumber));
        Set<UUID> people = new HashSet<>();
        tenancy.getMembers().forEach(m -> people.add(m.getUserId()));
        all.forEach(p -> {
            people.add(p.getPayerId());
            people.add(p.getRecordedBy());
        });
        Map<UUID, User> names = users.findAllById(people).stream().collect(Collectors.toMap(User::getId, Function.identity()));
        boolean landlord = myRole == TenancyRole.LANDLORD;
        List<PaymentView> paymentViews = all.stream().map(p -> new PaymentView(p.getId(), p.getAmountPaise(), p.getMethod(),
                p.getStatus(), p.getPayerId(), TenancyMapper.displayName(names.get(p.getPayerId())),
                TenancyMapper.displayName(names.get(p.getRecordedBy())), p.getPaidOn(), p.getReference(), p.getNote(),
                p.getGatewayPaymentId(), p.getFailureReason(), p.getDecisionReason(), p.getCreatedAt(), p.getSettledAt(),
                receiptNumbers.get(p.getId()),
                active && landlord && p.getStatus() == PaymentStatus.PENDING_CONFIRMATION,
                active && landlord && p.getStatus() == PaymentStatus.CONFIRMED)).toList();

        List<StatementRowView> statement = ledger.receivableStatement(tenancyId).stream()
                .map(r -> new StatementRowView(r.date(), r.kind(), r.description(), r.charged(), r.paid(), r.balance()))
                .toList();
        List<Party> tenants = tenancy.getMembers().stream()
                .filter(m -> m.getRole() == TenancyRole.TENANT)
                .map(TenancyMember::getUserId)
                .map(id -> new Party(id, TenancyMapper.displayName(names.get(id))))
                .toList();

        // Once the deposit has been applied at settlement, nothing is held any more.
        depositHeld = Math.min(depositHeld, Math.max(0, -books.balances().getOrDefault(Account.DEPOSIT_LIABILITY, 0L)));
        Totals totals = new Totals(Math.max(0, dueNow), Math.max(0, receivable), Math.max(0, -receivable), paid,
                tenancy.terms().securityDepositPaise(), depositHeld, tenancy.terms().monthlyRentPaise());
        LedgerCheck check = new LedgerCheck(books.balanced(), books.entries(), books.totalDebits(), books.totalCredits(),
                books.balances());
        // No payment gateway in a demo sandbox: nothing there may reach a real payment provider.
        GatewayMode mode = sandboxes.isSandboxTenancy(tenancyId) ? GatewayMode.DISABLED : gateway.mode();
        Permissions permissions = new Permissions(
                active && myRole == TenancyRole.TENANT && mode != GatewayMode.DISABLED && receivable > 0,
                active, landlord);
        return new RentOverview(active, mode, totals, nextDue, chargeViews, paymentViews, statement, check,
                tenants, permissions, tenancyEnd.lastDay(tenancy), tenancy.getStatus() == TenancyStatus.ENDED);
    }

    static ChargeStatus status(LocalDate due, Allocation.Covered covered, LocalDate today) {
        if (covered.remainingPaise() == 0) {
            return ChargeStatus.PAID;
        }
        if (due.isBefore(today)) {
            return ChargeStatus.OVERDUE;
        }
        if (covered.paidPaise() > 0) {
            return ChargeStatus.PARTLY_PAID;
        }
        return due.isEqual(today) ? ChargeStatus.DUE_TODAY : ChargeStatus.UPCOMING;
    }
}
