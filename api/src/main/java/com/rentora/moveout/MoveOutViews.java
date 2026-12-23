package com.rentora.moveout;

import com.rentora.inspection.InspectionStatus;
import com.rentora.tenancy.TenancyRole;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class MoveOutViews {

    private MoveOutViews() {}

    public record NoticeRequest(@NotNull LocalDate moveOutDate, @Size(max = 500) @Nullable String note) {}

    public record NoticeView(UUID id, String givenByName, @Nullable TenancyRole givenByRole, Instant givenAt, LocalDate moveOutDate,
            @Nullable String note, boolean canWithdraw) {}

    public record InspectionRef(UUID id, InspectionStatus status) {}

    /**
     * Everything the move-out page needs. {@code lastDay} is the agreed end date or the notice's move-out
     * date, whichever is earlier; null if open-ended with no notice.
     */
    public record MoveOutOverview(
            boolean active,
            int noticePeriodDays,
            @Nullable LocalDate agreedEndDate,
            @Nullable LocalDate lastDay,
            @Nullable NoticeView notice,
            boolean canGiveNotice,
            LocalDate earliestMoveOutDate,
            @Nullable InspectionRef moveIn,
            @Nullable InspectionRef moveOut,
            boolean canStartInspection,
            @Nullable String inspectionBlockedReason,
            @Nullable LocalDate inspectionOpensOn) {}
}
