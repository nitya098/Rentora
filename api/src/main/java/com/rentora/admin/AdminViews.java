package com.rentora.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** What administrators see: counts and operational state, never the contents of anyone's tenancy. */
public final class AdminViews {

    private AdminViews() {}

    public record Overview(
            Users users,
            Map<String, Long> tenanciesByStatus,
            Map<String, Long> inspectionsByStatus,
            Payments payments,
            Map<String, Long> repairsByStatus,
            Map<String, Long> settlementsByStatus,
            Agreements agreements,
            List<DailyCount> signups) {}

    public record Users(long total, long activeLast30Days, long newLast30Days, long suspended) {}

    /** Settled payments in the last 30 days, and online orders still open past the reconciliation window. */
    public record Payments(long settledLast30Days, long settledPaiseLast30Days, long openOrders, long awaitingConfirmation,
            long webhookEventsLast30Days) {}

    public record Agreements(long documents, long explanations, long aiExplanations, long questions, long aiTokensLast30Days) {}

    public record DailyCount(LocalDate day, long count) {}

    public record SystemStatus(
            String environment,
            String version,
            Instant startedAt,
            Component database,
            Component redis,
            String schemaVersion,
            String storage,
            String payments,
            String ai,
            boolean jobsEnabled,
            boolean metricsEnabled,
            Outbox outbox) {}

    /** Emails waiting, given up on, sent in the last day, and when the oldest waiting one was written. */
    public record Outbox(long pending, long dead, long sentLast24Hours, @Nullable Instant oldestPendingSince) {}

    public record Component(boolean up, long latencyMillis, String detail) {}

    public record UserRow(UUID id, String email, @Nullable String displayName, Instant createdAt, @Nullable Instant lastLoginAt, long tenancies,
            boolean admin, @Nullable Instant suspendedAt, @Nullable String suspendedReason) {}

    public record UserPage(List<UserRow> users, int page, int size, long total) {}

    public record ActionRow(UUID id, String admin, String action, String target, String detail, Instant createdAt) {}

    public record SuspendRequest(@NotBlank @Size(max = 300) String reason) {}
}
