package com.rentora.rent;

import com.rentora.audit.AuditLog;
import com.rentora.common.money.Money;
import com.rentora.common.ratelimit.RateLimiter;
import com.rentora.common.web.ApiException;
import com.rentora.common.web.WebLinks;
import com.rentora.demo.Sandboxes;
import com.rentora.ledger.Account;
import com.rentora.ledger.EntryKind;
import com.rentora.ledger.Ledger;
import com.rentora.ledger.Line;
import com.rentora.rent.RentViews.CheckoutResult;
import com.rentora.rent.RentViews.CheckoutView;
import com.rentora.rent.RentViews.OfflinePaymentRequest;
import com.rentora.rent.gateway.GatewayMode;
import com.rentora.rent.gateway.PaymentGateway;
import com.rentora.rent.gateway.PaymentGateway.GatewayException;
import com.rentora.rent.gateway.PaymentGateway.GatewayOrder;
import com.rentora.rent.gateway.PaymentGateway.GatewayPayment;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyAccess;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.tenancy.TenancyMember;
import com.rentora.tenancy.TenancyRole;
import com.rentora.tenancy.TenancyStatus;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Payments: online orders through the gateway, offline payments recorded by either side, and the
 * landlord's confirm, reject and void decisions. Every settled payment is posted to the ledger and gets a
 * receipt in the same transaction.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final TenancyAccess access;
    private final PaymentRepository payments;
    private final ReceiptRepository receipts;
    private final ChargeService chargeService;
    private final Ledger ledger;
    private final PaymentGateway gateway;
    private final RateLimiter rateLimiter;
    private final UserRepository users;
    private final RentMailer mailer;
    private final WebLinks links;
    private final AuditLog audit;
    private final JdbcClient jdbc;
    private final EntityManager entityManager;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    private final Sandboxes sandboxes;


    public PaymentService(ApplicationEventPublisher events, TenancyAccess access, PaymentRepository payments, ReceiptRepository receipts,
            ChargeService chargeService, Ledger ledger, PaymentGateway gateway, RateLimiter rateLimiter,
            UserRepository users, RentMailer mailer, WebLinks links, AuditLog audit, JdbcClient jdbc,
            EntityManager entityManager, Clock clock, Sandboxes sandboxes) {

        this.sandboxes = sandboxes;
        this.events = events;
        this.access = access;
        this.payments = payments;
        this.receipts = receipts;
        this.chargeService = chargeService;
        this.ledger = ledger;
        this.gateway = gateway;
        this.rateLimiter = rateLimiter;
        this.users = users;
        this.mailer = mailer;
        this.links = links;
        this.audit = audit;
        this.jdbc = jdbc;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    // ---- online ----

    /**
     * Creates a gateway order for a tenant. The amount can't exceed what's payable (owed now plus the next
     * upcoming charge). If two tenants pay at the same moment, the extra simply becomes an advance.
     */
    @Transactional
    public CheckoutView createOrder(UUID tenancyId, UUID userId, long amountPaise) {
        Tenancy tenancy = requireActive(tenancyId, userId);
        if (role(tenancy, userId) != TenancyRole.TENANT) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Tenants only", "Only tenants pay rent online.");
        }
        if (sandboxes.isSandboxTenancy(tenancyId)) {
            throw new ApiException(HttpStatus.CONFLICT, "Not in the demo",
                    "Online payments are off in the demo, so nothing reaches a real payment provider. Record a payment instead.");
        }
        if (gateway.mode() == GatewayMode.DISABLED) {
            throw new ApiException(HttpStatus.CONFLICT, "Online payments are off",
                    "Online payments aren't set up here. Pay your landlord directly and record the payment.");
        }
        rateLimiter.check("rent:order:" + userId, 10, Duration.ofHours(1));
        chargeService.ensureCharges(tenancy);
        long payable = payable(tenancyId);
        if (amountPaise > payable) {
            throw new ApiException(HttpStatus.CONFLICT, "More than what's owed", payable <= 0
                    ? "Nothing is owed right now."
                    : "You can pay at most " + Money.format(payable) + " right now.");
        }
        User payer = users.findById(userId).orElseThrow();
        Payment payment = Payment.online(tenancyId, userId, amountPaise, clock.instant());
        GatewayOrder order;
        try {
            order = gateway.createOrder(amountPaise, "rentora-" + payment.getId().toString().substring(0, 23),
                    Map.of("tenancy_id", tenancyId.toString(), "payment_id", payment.getId().toString()));
        } catch (GatewayException e) {
            log.warn("Creating a gateway order failed", e);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Payment service unavailable",
                    "We couldn't reach the payment service. Please try again in a minute.");
        }
        if (order.amountPaise() != amountPaise || !"INR".equals(order.currency())) {
            throw new IllegalStateException("Gateway created order " + order.id() + " for the wrong amount");
        }
        payment.attachOrder(order.id());
        payments.save(payment);
        String nickname = tenancy.getProperty().getNickname();
        return new CheckoutView(payment.getId(), gateway.mode(), gateway.keyId(), order.id(), amountPaise, "INR",
                "Rent for " + nickname, TenancyMapper.displayName(payer), payer.getEmail());
    }

    /**
     * The browser reports a successful checkout. The signature proves it came from the gateway; the
     * payment settles now, and the webhook that follows finds it already settled.
     */
    @Transactional
    public void completeCheckout(UUID tenancyId, UUID paymentId, UUID userId, CheckoutResult result) {
        access.requireMember(tenancyId, userId);
        Payment payment = payments.findForUpdate(paymentId)
                .filter(p -> p.getTenancyId().equals(tenancyId) && p.getPayerId().equals(userId))
                .orElseThrow(PaymentService::notFound);
        if (!result.gatewayOrderId().equals(payment.getGatewayOrderId())
                || !gateway.checkoutSignatureValid(result.gatewayOrderId(), result.gatewayPaymentId(), result.signature())) {
            log.warn("Rejected a checkout callback with an invalid signature for payment {}", paymentId);
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payment not verified",
                    "We couldn't verify this payment with the payment service. If money left your account, it will be matched automatically within a few minutes.");
        }
        capture(payment, result.gatewayPaymentId());
    }

    /**
     * Applies a payment the gateway reports (webhook or reconciliation). Returns a short outcome for logs.
     * Amount and currency must match the order exactly, or nothing is credited.
     */
    @Transactional
    public String applyGatewayPayment(GatewayPayment reported) {
        Optional<Payment> found = payments.findByOrderForUpdate(reported.orderId());
        if (found.isEmpty()) {
            return "ignored: unknown order";
        }
        Payment payment = found.get();
        return switch (reported.status()) {
            case "captured" -> {
                if (reported.amountPaise() != payment.getAmountPaise() || !"INR".equals(reported.currency())) {
                    log.error("Gateway reported {} {} for order {} but the order was for {} paise; not crediting",
                            reported.amountPaise(), reported.currency(), reported.orderId(), payment.getAmountPaise());
                    yield "rejected: amount mismatch";
                }
                yield capture(payment, reported.id()) ? "captured" : "already captured";
            }
            case "failed" -> payment.fail(reported.errorDescription()) ? "failed" : "ignored: payment not open";
            default -> "ignored: status " + reported.status();
        };
    }

    /** An order nobody completed within the expiry time. */
    @Transactional
    public boolean expire(UUID paymentId, Instant createdBefore) {
        Payment payment = payments.findForUpdate(paymentId).orElseThrow();
        return payment.getCreatedAt().isBefore(createdBefore) && payment.fail("Payment was not completed");
    }

    private boolean capture(Payment payment, String gatewayPaymentId) {
        if (!payment.capture(gatewayPaymentId, chargeService.today(), clock.instant())) {
            return false;
        }
        settle(payment, EntryKind.ONLINE_PAYMENT, Account.GATEWAY_CLEARING, "Paid online");
        return true;
    }

    // ---- offline ----

    /**
     * Money paid outside Rentora. Recorded by the landlord, it counts at once (they're confirming they
     * received it). Reported by a tenant, it waits for the landlord to confirm.
     */
    @Transactional
    public UUID recordOffline(UUID tenancyId, UUID userId, OfflinePaymentRequest request) {
        Tenancy tenancy = requireActive(tenancyId, userId);
        if (request.method() == PaymentMethod.ONLINE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Pick how it was paid", "Online payments are recorded automatically.");
        }
        LocalDate today = chargeService.today();
        if (request.paidOn().isAfter(today)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Date is in the future", "The payment date can't be in the future.");
        }
        if (request.paidOn().isBefore(tenancy.terms().startDate().minusDays(90))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Date too early", "The payment date is long before the tenancy started.");
        }
        boolean byLandlord = role(tenancy, userId) == TenancyRole.LANDLORD;
        UUID payerId = byLandlord ? tenantPayer(tenancy, request.payerId()) : userId;
        Payment payment = Payment.offline(tenancyId, payerId, userId, byLandlord, request.amountPaise(), request.method(),
                request.paidOn(), blankToNull(request.reference()), blankToNull(request.note()), clock.instant());
        payments.save(payment);
        String amount = Money.format(payment.getAmountPaise());
        if (byLandlord) {
            settle(payment, EntryKind.OFFLINE_PAYMENT, Account.LANDLORD_DIRECT, "Paid " + payment.getMethod().label());
        } else {
            User tenant = users.findById(userId).orElseThrow();
            audit.record(tenancyId, userId, "RENT_PAYMENT_REPORTED", TenancyMapper.displayName(tenant) + " reported paying "
                    + amount + " by " + payment.getMethod().inSentence() + ", waiting for the landlord to confirm");
            landlord(tenancy).flatMap(m -> users.findById(m.getUserId())).ifPresent(l -> mailer.paymentReported(l.getEmail(),
                    TenancyMapper.displayName(l), TenancyMapper.displayName(tenant), tenancy.getProperty().getNickname(), amount,
                    links.rentUrl(tenancyId)));
        }
        return payment.getId();
    }

    @Transactional
    public void confirm(UUID tenancyId, UUID paymentId, UUID userId) {
        Payment payment = landlordDecision(tenancyId, paymentId, userId);
        payment.confirm(userId, clock.instant());
        settle(payment, EntryKind.OFFLINE_PAYMENT, Account.LANDLORD_DIRECT, "Paid " + payment.getMethod().label());
    }

    @Transactional
    public void reject(UUID tenancyId, UUID paymentId, UUID userId, String reason) {
        Payment payment = landlordDecision(tenancyId, paymentId, userId);
        String why = requireReason(reason, "Say why, so your tenant knows what to check.");
        payment.reject(userId, why, clock.instant());
        audit.record(tenancyId, userId, "RENT_PAYMENT_REJECTED", "Landlord rejected a reported payment of "
                + Money.format(payment.getAmountPaise()) + ": " + why);
    }

    /** Reverses a confirmed offline payment recorded by mistake. The original entry and receipt stay. */
    @Transactional
    public void voidPayment(UUID tenancyId, UUID paymentId, UUID userId, String reason) {
        Payment payment = landlordDecision(tenancyId, paymentId, userId);
        String why = requireReason(reason, "Say why it's being voided; this stays on the record.");
        payment.voidPayment(userId, why, clock.instant());
        TenancyBooks.lock(jdbc, tenancyId);
        ledger.reverse(EntryKind.OFFLINE_PAYMENT, payment.getId(), EntryKind.PAYMENT_VOID, chargeService.today(),
                "Voided: " + payment.getMethod().label() + " payment of " + Money.format(payment.getAmountPaise()));
        audit.record(tenancyId, userId, "RENT_PAYMENT_VOIDED", "Landlord voided a payment of "
                + Money.format(payment.getAmountPaise()) + ": " + why);
    }

    // ---- settlement ----

    /**
     * Posts the payment to the ledger and issues its receipt. Runs under the tenancy's books lock, so the
     * receipt's allocation is computed against a stable picture of charges and earlier payments.
     */
    private void settle(Payment payment, EntryKind kind, Account cashAccount, String description) {
        UUID tenancyId = payment.getTenancyId();
        TenancyBooks.lock(jdbc, tenancyId);
        Tenancy tenancy = entityManager.find(Tenancy.class, tenancyId);
        chargeService.ensureCharges(tenancy);
        List<RentCharge> charges = chargeService.charges(tenancyId);
        long charged = charges.stream().mapToLong(RentCharge::getAmountPaise).sum();
        long paidBefore = charged - ledger.balances(tenancyId).getOrDefault(Account.TENANT_RECEIVABLE, 0L);

        String text = description + (payment.getReference() != null ? " · ref " + payment.getReference() : "");
        ledger.post(tenancyId, kind, payment.getId(), payment.getPaidOn(), truncate(text, 200), List.of(
                Line.debit(cashAccount, payment.getAmountPaise()),
                Line.credit(Account.TENANT_RECEIVABLE, payment.getAmountPaise())));

        long sequence = jdbc.sql("select nextval('receipt_number_seq')").query(Long.class).single();
        Receipt receipt = new Receipt(payment, "RNT-%06d".formatted(sequence), clock.instant(),
                Allocation.apply(ChargeService.dues(charges), paidBefore, payment.getAmountPaise()));
        entityManager.persist(receipt);

        String amount = Money.format(payment.getAmountPaise());
        User payer = users.findById(payment.getPayerId()).orElseThrow();
        audit.record(tenancyId, payment.getRecordedBy(), "RENT_PAYMENT_RECEIVED", amount + " from "
                + TenancyMapper.displayName(payer) + " (" + payment.getMethod().inSentence() + "), receipt "
                + receipt.getNumber());
        String nickname = tenancy.getProperty().getNickname();
        String link = links.rentUrl(tenancyId);
        mailer.receiptIssued(payer.getEmail(), TenancyMapper.displayName(payer), nickname, amount, receipt.getNumber(), link);
        landlord(tenancy).flatMap(m -> users.findById(m.getUserId())).ifPresent(l ->
                mailer.receiptIssued(l.getEmail(), TenancyMapper.displayName(l), nickname, amount, receipt.getNumber(), link));
        events.publishEvent(new PaymentSettledEvent(tenancyId, payment.getId()));
    }

    /** What tenants can pay now: everything charged so far (incl. the next upcoming charge) minus payments. */
    long payable(UUID tenancyId) {
        return ledger.balances(tenancyId).getOrDefault(Account.TENANT_RECEIVABLE, 0L);
    }

    // ---- helpers ----

    private Tenancy requireActive(UUID tenancyId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        if (tenancy.getStatus() != TenancyStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "Tenancy not active",
                    "Rent tracking starts once everyone has confirmed the tenancy.");
        }
        return tenancy;
    }

    private Payment landlordDecision(UUID tenancyId, UUID paymentId, UUID userId) {
        Tenancy tenancy = requireActive(tenancyId, userId);
        if (role(tenancy, userId) != TenancyRole.LANDLORD) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Landlord only", "Only the landlord can do this.");
        }
        return payments.findForUpdate(paymentId)
                .filter(p -> p.getTenancyId().equals(tenancyId))
                .orElseThrow(PaymentService::notFound);
    }

    private static TenancyRole role(Tenancy tenancy, UUID userId) {
        return tenancy.member(userId).orElseThrow().getRole();
    }

    static Optional<TenancyMember> landlord(Tenancy tenancy) {
        return tenancy.getMembers().stream().filter(m -> m.getRole() == TenancyRole.LANDLORD).findFirst();
    }

    private static UUID tenantPayer(Tenancy tenancy, UUID payerId) {
        List<TenancyMember> tenants = tenancy.getMembers().stream().filter(m -> m.getRole() == TenancyRole.TENANT).toList();
        if (payerId == null) {
            if (tenants.size() == 1) {
                return tenants.get(0).getUserId();
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "Who paid?", "Choose which tenant made this payment.");
        }
        return tenants.stream().map(TenancyMember::getUserId).filter(payerId::equals).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Who paid?", "The payer must be a tenant of this tenancy."));
    }

    private static String requireReason(String reason, String message) {
        if (reason == null || reason.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Reason needed", message);
        }
        return reason.strip();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "Payment not found", "We couldn't find that payment.");
    }
}
