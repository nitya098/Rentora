package com.rentora.settlement;

import com.rentora.inspection.ItemChange;
import com.rentora.inspection.ItemCondition;
import com.rentora.rent.PaymentMethod;
import com.rentora.repair.CostBorneBy;
import com.rentora.repair.RepairStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Request and response shapes for the deposit settlement. Amounts are paise. */
public final class SettlementViews {

    private SettlementViews() {}

    // ---- requests ----

    public record ClaimRequest(
            @NotNull ClaimKind kind,
            @NotBlank @Size(max = 1000) String description,
            @Min(100) @Max(1_000_000_000L) long amountPaise,
            UUID inspectionItemId,
            UUID repairTicketId) {}

    public enum Decision {
        ACCEPT,
        DISPUTE
    }

    public record RespondRequest(@NotNull Decision decision, @Size(max = 1000) String reason, @Min(0) Long counterPaise) {}

    public record ReviseRequest(@Min(100) long amountPaise, @Size(max = 1000) String note) {}

    public record NoteRequest(@Size(max = 1000) String note) {}

    public record RefundRequest(@NotNull PaymentMethod method, @NotNull LocalDate paidOn, @Size(max = 100) String reference) {}

    // ---- responses ----

    public record PhotoRef(UUID id, String url) {}

    /** A move-out inspection item, before and after. */
    public record ItemEvidence(UUID itemId, String name, String roomName, ItemCondition before, ItemCondition after,
            ItemChange change, String beforeNote, String afterNote, List<PhotoRef> beforePhotos, List<PhotoRef> afterPhotos) {}

    public record RepairEvidence(UUID ticketId, int number, String title, RepairStatus status, Long costPaise,
            CostBorneBy costBorneBy) {}

    public record ClaimActions(boolean edit, boolean respond, boolean revise, boolean withdraw) {}

    public record ClaimView(UUID id, int position, ClaimKind kind, String description, long originalPaise, long amountPaise,
            ClaimStatus status, String responseReason, Long counterPaise, String respondedByName, Instant respondedAt,
            ItemEvidence item, RepairEvidence repair, ClaimActions actions) {}

    public record RefundView(UUID id, long amountPaise, PaymentMethod method, LocalDate paidOn, String reference,
            Instant recordedAt, RefundStatus status, String decisionReason) {}

    public record EventView(SettlementEventKind kind, String actorName, String message, Instant createdAt) {}

    /**
     * {@code deposit}: the deposit charged (what's held on the tenants' behalf); {@code depositPaid}: how much of it
     * was actually paid; {@code owed}: rent and other charges still unpaid (negative: paid in advance);
     * {@code deductions}: claims not withdrawn; {@code net}: deposit − owed − deductions (positive: refund due;
     * negative: tenants owe). Live until agreement, then frozen.
     */
    public record Totals(long depositPaise, long depositPaidPaise, long owedPaise, long deductionsPaise, long netPaise,
            boolean frozen) {}

    /** A move-out item in worse condition than at move-in, not yet claimed. */
    public record Suggestion(UUID itemId, String name, String roomName, ItemCondition before, ItemCondition after) {}

    public record RepairOption(UUID ticketId, int number, String title, Long costPaise, CostBorneBy costBorneBy) {}

    public record Actions(boolean start, boolean addClaims, boolean propose, boolean finalizeAfterDeadline,
            boolean recordRefund, boolean confirmRefund, boolean reportNotReceived) {}

    public record SettlementView(
            boolean exists,
            boolean isLandlord,
            String blockedReason,
            SettlementStatus status,
            Instant createdAt,
            Instant proposedAt,
            Instant responseDueAt,
            boolean deadlinePassed,
            Instant agreedAt,
            Settlement.AgreementBasis agreementBasis,
            Totals totals,
            List<ClaimView> claims,
            RefundView refund,
            List<EventView> events,
            List<Suggestion> suggestions,
            List<RepairOption> repairs,
            Actions actions,
            String recordHash) {}
}
