package com.rentora.tenancy;

import com.rentora.property.ItemCategory;
import com.rentora.property.PropertyDetails;
import com.rentora.property.PropertyType;
import com.rentora.property.RoomTemplates;
import com.rentora.property.RoomType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** Request bodies for tenancy, room and invite endpoints, with their validation rules. */
public final class TenancyRequests {

    /** ₹1 crore a month: generous upper bound that still catches typos (an extra zero or two). */
    static final long MAX_RENT_PAISE = 1_00_00_000_00L;

    private TenancyRequests() {}

    public record PropertyRequest(
            @NotBlank @Size(max = 80) String nickname,
            @NotBlank @Size(max = 200) String addressLine1,
            @Size(max = 200) @Nullable String addressLine2,
            @Size(max = 100) @Nullable String locality,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Pattern(regexp = "[1-9][0-9]{5}", message = "must be a 6-digit PIN code") String pincode,
            @NotNull PropertyType propertyType) {

        public PropertyDetails toDetails() {
            return new PropertyDetails(
                    nickname.strip(),
                    addressLine1.strip(),
                    blankToNull(addressLine2),
                    blankToNull(locality),
                    city.strip(),
                    state.strip(),
                    pincode.strip(),
                    propertyType);
        }
    }

    public record TermsRequest(
            @Min(value = 100, message = "must be at least ₹1") @Max(MAX_RENT_PAISE) long monthlyRentPaise,
            @Min(0) @Max(MAX_RENT_PAISE * 24) long securityDepositPaise,
            @Min(1) @Max(28) int rentDueDay,
            @NotNull LocalDate startDate,
            @Nullable LocalDate endDate,
            @Min(0) @Max(365) int noticePeriodDays) {

        @AssertTrue(message = "end date must be after the start date")
        public boolean isEndDateAfterStart() {
            return endDate == null || startDate == null || endDate.isAfter(startDate);
        }

        public TenancyTerms toTerms() {
            return new TenancyTerms(
                    monthlyRentPaise, securityDepositPaise, rentDueDay, startDate, endDate, noticePeriodDays);
        }
    }

    public record CreateTenancyRequest(
            @Valid @NotNull PropertyRequest property,
            @Valid @NotNull TermsRequest terms,
            @NotNull TenancyRole myRole,
            @NotNull RoomTemplates.Layout layout) {}

    public record ConfirmRequest(@Min(1) int termsVersion) {}

    public record RoomRequest(@NotBlank @Size(max = 60) String name, @NotNull RoomType roomType, boolean withDefaultItems) {}

    public record RenameRoomRequest(@NotBlank @Size(max = 60) String name) {}

    public record ItemRequest(@NotBlank @Size(max = 80) String name, @NotNull ItemCategory category, @Min(1) @Max(99) int quantity) {}

    public record InviteRequest(@NotNull TenancyRole role, @Email @Size(max = 320) @Nullable String email) {}

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
