package com.rentora.tenancy;

import java.time.LocalDate;
import org.springframework.stereotype.Component;

/** When a tenancy ends: the agreed end date, or an earlier move-out date set by notice. */
@Component
public class TenancyEnd {

    private final TenancyNoticeRepository notices;

    public TenancyEnd(TenancyNoticeRepository notices) {
        this.notices = notices;
    }

    /** The last day of the tenancy, or null if it's open-ended and nobody has given notice. */
    public LocalDate lastDay(Tenancy tenancy) {
        LocalDate agreed = tenancy.terms().endDate();
        LocalDate notice = notices.findActive(tenancy.getId()).map(TenancyNotice::getMoveOutDate).orElse(null);
        if (notice == null) {
            return agreed;
        }
        return agreed == null || notice.isBefore(agreed) ? notice : agreed;
    }

    /** The agreed terms with the end date replaced by the effective last day. */
    public TenancyTerms effectiveTerms(Tenancy tenancy) {
        TenancyTerms t = tenancy.terms();
        return new TenancyTerms(t.monthlyRentPaise(), t.securityDepositPaise(), t.rentDueDay(), t.startDate(),
                lastDay(tenancy), t.noticePeriodDays());
    }
}
