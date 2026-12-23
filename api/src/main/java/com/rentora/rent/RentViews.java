package com.rentora.rent;

import com.rentora.ledger.Account;
import com.rentora.ledger.EntryKind;
import com.rentora.rent.gateway.GatewayMode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Request and response shapes for the rent API. Amounts are paise. */
public final class RentViews {

    private RentViews() {}

    // ---- requests ----

    /** At least ₹1, at most ₹1 crore per payment. */
    public record OrderRequest(@Min(100) @Max(1_000_000_000L) long amountPaise) {}

    /** What Razorpay Checkout hands the browser after a successful payment. */
    public record CheckoutResult(
            @NotBlank @Size(max = 64) String gatewayOrderId,
            @NotBlank @Size(max = 64) String gatewayPaymentId,
            @NotBlank @Size(max = 128) String signature) {}

    public record OfflinePaymentRequest(
            @Min(100) @Max(1_000_000_000L) long amountPaise,
            @NotNull PaymentMethod method,
            @NotNull LocalDate paidOn,
            @Nullable UUID payerId,
            @Size(max = 100) @Nullable String reference,
            @Size(max = 500) @Nullable String note) {}

    public record DecisionRequest(@Size(max = 300) @Nullable String reason) {}

    public record SimulateRequest(boolean succeed) {}

    // ---- responses ----

    public enum ChargeStatus {
        PAID,
        PARTLY_PAID,
        OVERDUE,
        DUE_TODAY,
        UPCOMING
    }

    public record ChargeView(UUID id, ChargeKind kind, String label, @Nullable String period, LocalDate dueDate, long amountPaise,
            long paidPaise, long remainingPaise, ChargeStatus status) {}

    public record PaymentView(UUID id, long amountPaise, PaymentMethod method, PaymentStatus status, UUID payerId,
            String payerName, String recordedByName, @Nullable LocalDate paidOn, @Nullable String reference, @Nullable String note,
            @Nullable String gatewayPaymentId, @Nullable String failureReason, @Nullable String decisionReason, Instant createdAt, @Nullable Instant settledAt,
            @Nullable String receiptNumber, boolean canConfirm, boolean canVoid) {}

    public record StatementRowView(LocalDate date, EntryKind kind, String description, long chargedPaise, long paidPaise,
            long balancePaise) {}

    /**
     * {@code dueNowPaise}: owed for charges already due. {@code payablePaise}: owed including the next
     * upcoming charge (the most a tenant can pay online). {@code advancePaise}: paid beyond everything charged.
     */
    public record Totals(long dueNowPaise, long payablePaise, long advancePaise, long paidToDatePaise,
            long depositPaise, long depositHeldPaise, long monthlyRentPaise) {}

    public record LedgerCheck(boolean balanced, long entries, long totalDebitsPaise, long totalCreditsPaise,
            Map<Account, Long> balances) {}

    public record Party(UUID userId, String name) {}

    public record Permissions(boolean canPayOnline, boolean canRecordPayment, boolean isLandlord) {}

    public record RentOverview(boolean active, GatewayMode gateway, Totals totals, @Nullable ChargeView nextDue,
            List<ChargeView> charges, List<PaymentView> payments, List<StatementRowView> statement, LedgerCheck ledger,
            List<Party> tenants, Permissions permissions, @Nullable LocalDate endsOn, boolean ended) {}

    /** Everything the browser needs to open checkout for one order. */
    public record CheckoutView(UUID paymentId, GatewayMode gateway, @Nullable String keyId, String orderId, long amountPaise,
            String currency, String description, String payerName, String payerEmail) {}

    /** The simulated checkout's answer: the same fields Razorpay Checkout returns, or a failure. */
    public record SimulatedCheckout(boolean succeeded, String gatewayOrderId, String gatewayPaymentId, @Nullable String signature,
            @Nullable String error) {}
}
