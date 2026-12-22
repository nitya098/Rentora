package com.rentora.moveout;

import com.rentora.inspection.InspectionStatus;
import com.rentora.tenancy.TenancyRole;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class MoveOutViews {

    private MoveOutViews() {}

    public record NoticeRequest(@NotNull LocalDate moveOutDate, @Size(max = 500) String note) {}

    public record NoticeView(UUID id, String givenByName, TenancyRole givenByRole, Instant givenAt, LocalDate moveOutDate,
            String note, boolean canWithdraw) {}

    public record InspectionRef(UUID id, InspectionStatus status) {}

    /**
     * Everything the move-out page needs. {@code lastDay} is the agreed end date or the notice's move-out
     * date, whichever is earlier; null if open-ended with no notice.
     */
    public record MoveOutOverview(
            boolean active,
            int noticePeriodDays,
            LocalDate agreedEndDate,
            LocalDate lastDay,
            NoticeView notice,
            boolean canGiveNotice,
            LocalDate earliestMoveOutDate,
            InspectionRef moveIn,
            InspectionRef moveOut,
            boolean canStartInspection,
            String inspectionBlockedReason,
            LocalDate inspectionOpensOn) {}
}
