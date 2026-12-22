package com.rentora.moveout;

import com.rentora.audit.AuditLog;
import com.rentora.common.web.ApiException;
import com.rentora.inspection.InspectionRepository;
import com.rentora.inspection.InspectionType;
import com.rentora.inspection.MoveOutRules;
import com.rentora.inspection.WebLinks;
import com.rentora.moveout.MoveOutViews.InspectionRef;
import com.rentora.moveout.MoveOutViews.MoveOutOverview;
import com.rentora.moveout.MoveOutViews.NoticeRequest;
import com.rentora.moveout.MoveOutViews.NoticeView;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyAccess;
import com.rentora.tenancy.TenancyEnd;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.tenancy.TenancyNotice;
import com.rentora.tenancy.TenancyNoticeRepository;
import com.rentora.tenancy.TenancyStatus;
import com.rentora.tenancy.TenancyTerms;
import com.rentora.user.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notice to vacate and the move-out overview. Either side can give notice; it must respect the agreed
 * notice period and can't go past the agreed end date. While it stands, it ends rent on the move-out date.
 */
@Service
public class MoveOutService {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final TenancyAccess access;
    private final TenancyNoticeRepository notices;
    private final TenancyEnd tenancyEnd;
    private final InspectionRepository inspections;
    private final MoveOutRules rules;
    private final UserRepository users;
    private final AuditLog audit;
    private final MoveOutMailer mailer;
    private final WebLinks links;
    private final Clock clock;

    public MoveOutService(TenancyAccess access, TenancyNoticeRepository notices, TenancyEnd tenancyEnd,
            InspectionRepository inspections, MoveOutRules rules, UserRepository users, AuditLog audit,
            MoveOutMailer mailer, WebLinks links, Clock clock) {
        this.access = access;
        this.notices = notices;
        this.tenancyEnd = tenancyEnd;
        this.inspections = inspections;
        this.rules = rules;
        this.users = users;
        this.audit = audit;
        this.mailer = mailer;
        this.links = links;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public MoveOutOverview overview(UUID tenancyId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        TenancyTerms terms = tenancy.terms();
        boolean active = tenancy.getStatus() == TenancyStatus.ACTIVE;
        TenancyNotice notice = notices.findActive(tenancyId).orElse(null);
        InspectionRef moveIn = inspections.findByTenancyIdAndType(tenancyId, InspectionType.MOVE_IN)
                .map(i -> new InspectionRef(i.getId(), i.getStatus())).orElse(null);
        InspectionRef moveOut = inspections.findByTenancyIdAndType(tenancyId, InspectionType.MOVE_OUT)
                .map(i -> new InspectionRef(i.getId(), i.getStatus())).orElse(null);
        MoveOutRules.Eligibility eligibility = rules.check(tenancy);
        NoticeView noticeView = null;
        if (notice != null) {
            var giver = users.findById(notice.getGivenBy()).orElse(null);
            noticeView = new NoticeView(notice.getId(), TenancyMapper.displayName(giver),
                    tenancy.member(notice.getGivenBy()).map(m -> m.getRole()).orElse(null), notice.getGivenAt(),
                    notice.getMoveOutDate(), notice.getNote(), canWithdraw(notice, userId, moveOut));
        }
        return new MoveOutOverview(active, terms.noticePeriodDays(), terms.endDate(), tenancyEnd.lastDay(tenancy),
                noticeView, active && notice == null, earliest(terms), moveIn, moveOut,
                moveOut == null && eligibility.allowed(), moveOut == null ? eligibility.reason() : null,
                eligibility.opensOn());
    }

    @Transactional
    public MoveOutOverview giveNotice(UUID tenancyId, UUID userId, NoticeRequest request) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        if (tenancy.getStatus() != TenancyStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "Tenancy not active", "Notice can only be given on an active tenancy.");
        }
        if (notices.findActive(tenancyId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Notice already given",
                    "Notice has already been given. It must be withdrawn before a new one can be given.");
        }
        TenancyTerms terms = tenancy.terms();
        LocalDate earliest = earliest(terms);
        LocalDate date = request.moveOutDate();
        if (date.isBefore(earliest)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Too soon", "With " + terms.noticePeriodDays()
                    + " days' notice, the earliest move-out date is " + DATE.format(earliest) + ".");
        }
        if (terms.endDate() != null && date.isAfter(terms.endDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "After the agreed end",
                    "The tenancy already ends on " + DATE.format(terms.endDate()) + ".");
        }
        String note = request.note() == null || request.note().isBlank() ? null : request.note().strip();
        notices.save(new TenancyNotice(tenancyId, userId, date, note, clock.instant()));
        String giver = name(userId);
        audit.record(tenancyId, userId, "NOTICE_GIVEN", "%s gave notice; the last day of the tenancy is %s"
                .formatted(giver, DATE.format(date)));
        String link = links.moveOutUrl(tenancyId);
        tenancy.getMembers().stream()
                .filter(m -> !m.getUserId().equals(userId))
                .forEach(m -> users.findById(m.getUserId()).ifPresent(u -> mailer.noticeGiven(u.getEmail(),
                        TenancyMapper.displayName(u), giver, tenancy.getProperty().getNickname(), DATE.format(date), link)));
        return overview(tenancyId, userId);
    }

    /** Only the person who gave notice, before the move-out date and before the move-out inspection starts. */
    @Transactional
    public MoveOutOverview withdrawNotice(UUID tenancyId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        TenancyNotice notice = notices.findActive(tenancyId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No notice", "No notice has been given."));
        InspectionRef moveOut = inspections.findByTenancyIdAndType(tenancyId, InspectionType.MOVE_OUT)
                .map(i -> new InspectionRef(i.getId(), i.getStatus())).orElse(null);
        if (!canWithdraw(notice, userId, moveOut)) {
            throw new ApiException(HttpStatus.CONFLICT, "Can't withdraw", !notice.getGivenBy().equals(userId)
                    ? "Only the person who gave notice can withdraw it."
                    : "Notice can't be withdrawn once the move-out inspection has started or the date has passed.");
        }
        notice.withdraw(userId, clock.instant());
        String who = name(userId);
        audit.record(tenancyId, userId, "NOTICE_WITHDRAWN", who + " withdrew their notice; the tenancy continues on the agreed terms");
        String link = links.moveOutUrl(tenancyId);
        tenancy.getMembers().stream()
                .filter(m -> !m.getUserId().equals(userId))
                .forEach(m -> users.findById(m.getUserId()).ifPresent(u -> mailer.noticeWithdrawn(u.getEmail(),
                        TenancyMapper.displayName(u), who, tenancy.getProperty().getNickname(), link)));
        return overview(tenancyId, userId);
    }

    private boolean canWithdraw(TenancyNotice notice, UUID userId, InspectionRef moveOut) {
        return notice.getGivenBy().equals(userId) && moveOut == null && today().isBefore(notice.getMoveOutDate());
    }

    /** Today plus the notice period, but never after the agreed end date. */
    private LocalDate earliest(TenancyTerms terms) {
        LocalDate earliest = today().plusDays(terms.noticePeriodDays());
        if (earliest.isBefore(terms.startDate())) {
            earliest = terms.startDate();
        }
        return terms.endDate() != null && earliest.isAfter(terms.endDate()) ? terms.endDate() : earliest;
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), INDIA);
    }

    private String name(UUID userId) {
        return TenancyMapper.displayName(users.findById(userId).orElse(null));
    }
}
