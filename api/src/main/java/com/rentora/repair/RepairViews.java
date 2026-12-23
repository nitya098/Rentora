package com.rentora.repair;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class RepairViews {

    private RepairViews() {}

    // ---- requests ----

    public record RaiseRequest(
            @NotBlank @Size(max = 120) String title,
            @NotBlank @Size(max = 2000) String description,
            @NotNull RepairCategory category,
            @NotNull RepairUrgency urgency,
            @Size(max = 60) @Nullable String roomName) {}

    public record MessageRequest(@Size(max = 2000) @Nullable String message) {}

    public record ResolveRequest(
            @Size(max = 2000) @Nullable String message,
            @Min(0) @Max(100_000_000_00L) @Nullable Long costPaise,
            @Nullable CostBorneBy costBorneBy) {}

    // ---- responses ----

    public record PhotoView(UUID id, String url, String sha256, Instant receivedAt, String uploadedByName) {}

    public record EventView(UUID id, RepairEventKind kind, String actorName, @Nullable String message, Instant createdAt,
            List<PhotoView> photos) {}

    public record TicketSummary(UUID id, int number, String title, RepairCategory category, RepairUrgency urgency,
            @Nullable String roomName, RepairStatus status, String raisedByName, Instant raisedAt, Instant responseDueAt,
            boolean overdue, Instant updatedAt, int photos, int comments) {}

    /** What the viewer can do to this ticket right now. */
    public record Actions(boolean acknowledge, boolean start, boolean resolve, boolean close, boolean reopen,
            boolean cancel, boolean comment) {}

    public record TicketDetail(TicketSummary summary, String description, @Nullable Long costPaise, @Nullable CostBorneBy costBorneBy,
            @Nullable Instant acknowledgedAt, @Nullable Instant resolvedAt, @Nullable Instant closedAt, List<EventView> events, Actions actions) {}

    /** Open = still with the landlord; waiting = marked fixed, waiting for a tenant to confirm. */
    public record TicketList(int open, int overdue, int awaitingConfirmation, List<TicketSummary> tickets,
            boolean canRaise, List<String> rooms) {}
}
