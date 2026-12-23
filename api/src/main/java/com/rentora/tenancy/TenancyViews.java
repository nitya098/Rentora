package com.rentora.tenancy;

import com.rentora.property.ItemCategory;
import com.rentora.property.PropertyType;
import com.rentora.property.RoomType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Response bodies. Entities are never serialised directly. */
public final class TenancyViews {

    private TenancyViews() {}

    public record PropertyView(
            UUID id,
            String nickname,
            String addressLine1,
            @Nullable String addressLine2,
            @Nullable String locality,
            String city,
            String state,
            String pincode,
            PropertyType propertyType) {}

    public record TermsView(
            long monthlyRentPaise,
            long securityDepositPaise,
            int rentDueDay,
            LocalDate startDate,
            @Nullable LocalDate endDate,
            int noticePeriodDays) {}

    public record MemberView(
            UUID userId,
            String displayName,
            @Nullable String email,
            TenancyRole role,
            boolean confirmedCurrentVersion,
            @Nullable Instant confirmedAt,
            boolean isMe) {}

    public record ItemView(UUID id, String name, ItemCategory category, int quantity) {}

    public record RoomView(UUID id, String name, RoomType roomType, List<ItemView> items) {}

    public record InviteView(UUID id, TenancyRole role, @Nullable String email, Instant createdAt, Instant expiresAt) {}

    public record TenancySummary(
            UUID id,
            TenancyStatus status,
            TenancyRole myRole,
            String propertyNickname,
            String city,
            long monthlyRentPaise,
            LocalDate startDate,
            List<String> otherMembers,
            boolean needsMyConfirmation) {}

    public record TenancyDetail(
            UUID id,
            TenancyStatus status,
            TenancyRole myRole,
            int termsVersion,
            boolean iHaveConfirmed,
            boolean editable,
            PropertyView property,
            TermsView terms,
            List<MemberView> members,
            List<InviteView> pendingInvites,
            List<RoomView> rooms,
            Instant createdAt,
            @Nullable Instant activatedAt) {}

    public record ActivityView(UUID id, String action, String summary, String actorName, Instant createdAt) {}

    /** Returned once when an invite is created: the only time the raw token is visible. */
    public record CreatedInvite(UUID id, TenancyRole role, @Nullable String email, String token, Instant expiresAt, boolean emailed) {}

    /** What someone holding an invite link may see before accepting. */
    public record InvitePreview(
            String propertyNickname,
            String city,
            TenancyRole role,
            String invitedBy,
            long monthlyRentPaise,
            long securityDepositPaise,
            LocalDate startDate,
            boolean restrictedToEmail,
            Instant expiresAt) {}

    public record AcceptedInvite(UUID tenancyId) {}
}
