package com.rentora.inspection;

import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyEnd;
import com.rentora.tenancy.TenancyStatus;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * When the move-out inspection can start: the tenancy is active, the move-in record is locked (it's the
 * baseline everything is compared against), and the move-out date is at most two weeks away.
 */
@Component
public class MoveOutRules {

    static final int OPENS_DAYS_BEFORE = 14;
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final InspectionRepository inspections;
    private final TenancyEnd tenancyEnd;
    private final Clock clock;

    public MoveOutRules(InspectionRepository inspections, TenancyEnd tenancyEnd, Clock clock) {
        this.inspections = inspections;
        this.tenancyEnd = tenancyEnd;
        this.clock = clock;
    }

    /** {@code reason} explains why not, when {@code allowed} is false. */
    public record Eligibility(boolean allowed, String reason, LocalDate opensOn) {}

    public Eligibility check(Tenancy tenancy) {
        LocalDate lastDay = tenancyEnd.lastDay(tenancy);
        LocalDate opensOn = lastDay == null ? null : lastDay.minusDays(OPENS_DAYS_BEFORE);
        if (tenancy.getStatus() != TenancyStatus.ACTIVE) {
            return new Eligibility(false, "The tenancy isn't active.", opensOn);
        }
        boolean moveInLocked = inspections.findByTenancyIdAndType(tenancy.getId(), InspectionType.MOVE_IN)
                .map(i -> i.getStatus() == InspectionStatus.LOCKED)
                .orElse(false);
        if (!moveInLocked) {
            return new Eligibility(false,
                    "The move-in record needs to be signed and locked first. Move-out is compared against it.", opensOn);
        }
        if (lastDay == null) {
            return new Eligibility(false, "Give notice first, so there's a move-out date.", null);
        }
        if (LocalDate.ofInstant(clock.instant(), INDIA).isBefore(opensOn)) {
            return new Eligibility(false, "The move-out inspection opens on " + DATE.format(opensOn)
                    + ", two weeks before the tenancy ends.", opensOn);
        }
        return new Eligibility(true, null, opensOn);
    }
}
