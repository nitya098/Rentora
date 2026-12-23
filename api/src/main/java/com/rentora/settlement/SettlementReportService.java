package com.rentora.settlement;

import static com.rentora.report.PdfComposer.DANGER;
import static com.rentora.report.PdfComposer.INK;
import static com.rentora.report.PdfComposer.INK_FAINT;
import static com.rentora.report.PdfComposer.INK_SOFT;
import static com.rentora.report.PdfComposer.LINE;
import static com.rentora.report.PdfComposer.PARCHMENT;
import static com.rentora.report.PdfComposer.SAGE;
import static com.rentora.report.PdfComposer.SAGE_SOFT;
import static com.rentora.report.PdfComposer.WARNING_SOFT;

import com.rentora.common.money.Money;
import com.rentora.common.web.ApiException;
import com.rentora.inspection.ItemCondition;
import com.rentora.property.PropertyDetails;
import com.rentora.report.PdfComposer;
import com.rentora.report.Thumbnails;
import com.rentora.settlement.SettlementViews.ClaimView;
import com.rentora.settlement.SettlementViews.EventView;
import com.rentora.settlement.SettlementViews.PhotoRef;
import com.rentora.settlement.SettlementViews.SettlementView;
import com.rentora.storage.PhotoRecords;
import com.rentora.storage.PhotoStorage;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyAccess;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.tenancy.TenancyMember;
import com.rentora.tenancy.TenancyRole;
import com.rentora.user.UserRepository;
import com.rentora.verify.IssuedDocuments;
import java.awt.Color;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The deposit settlement statement: totals, every deduction with its evidence (move-in vs move-out, photos,
 * repair tickets) and both sides' positions, and the full history. Useful as-is for mediation.
 */
@Service
public class SettlementReportService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH).withZone(IST);
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(IST);
    private static final float THUMB = 92;

    private final SettlementService settlements;
    private final TenancyAccess access;
    private final UserRepository users;
    private final PhotoStorage storage;
    private final List<PhotoRecords> photoRecords;
    private final Clock clock;

    private final IssuedDocuments issued;

    public SettlementReportService(SettlementService settlements, TenancyAccess access, UserRepository users,
            PhotoStorage storage, List<PhotoRecords> photoRecords, Clock clock, IssuedDocuments issued) {
        this.issued = issued;
        this.settlements = settlements;
        this.access = access;
        this.users = users;
        this.storage = storage;
        this.photoRecords = photoRecords;
        this.clock = clock;
    }

    /** {@code code} is the verification code printed on the PDF. */
    public record Pdf(String filename, byte[] bytes, String code) {}

    @Transactional
    public Pdf render(UUID tenancyId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        SettlementView view = settlements.view(tenancyId, userId);
        if (!view.exists() || (view.status() == SettlementStatus.DRAFT && !view.isLandlord())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No statement yet", "The deposit settlement hasn't been proposed yet.");
        }
        PropertyDetails property = tenancy.getProperty().details();
        boolean agreed = view.totals().frozen();
        try (PdfComposer pdf = new PdfComposer("Deposit settlement: " + property.nickname(), "Rentora deposit settlement statement")) {
            pdf.write("RENTORA · DEPOSIT SETTLEMENT STATEMENT", pdf.semibold, 8, SAGE, 48, pdf.y() - 8);
            pdf.space(18);
            pdf.paragraph(property.nickname(), pdf.serif, 22, INK);
            pdf.paragraph(Stream.of(property.addressLine1(), property.addressLine2(), property.locality(), property.city(),
                            property.state() + " " + property.pincode())
                    .filter(Objects::nonNull).collect(Collectors.joining(", ")), pdf.regular, 10, INK_SOFT);
            pdf.space(14);
            banner(pdf, view);

            // The result, large.
            long net = view.totals().netPaise();
            float top = pdf.y();
            pdf.rect(48, top, 499, 70, net >= 0 ? SAGE_SOFT : WARNING_SOFT);
            pdf.write(net >= 0 ? (agreed ? "Refund due to the tenants" : "Refund due to the tenants, as proposed")
                    : (agreed ? "Balance the tenants owe" : "Balance the tenants would owe, as proposed"), pdf.regular, 9, INK_SOFT, 64, top - 20);
            pdf.write(Money.format(Math.abs(net)), pdf.serif, 26, INK, 64, top - 52);
            pdf.space(84);

            Map<String, String> sums = new LinkedHashMap<>();
            sums.put("Security deposit (held for the tenants)", Money.format(view.totals().depositPaise()));
            sums.put("Of which actually paid", Money.format(view.totals().depositPaidPaise()));
            long owed = view.totals().owedPaise();
            sums.put(owed >= 0 ? "Rent and charges still unpaid" : "Paid in advance", Money.format(Math.abs(owed)));
            sums.put(agreed ? "Deductions agreed" : "Deductions claimed", Money.format(view.totals().deductionsPaise()));
            sums.put(net >= 0 ? "Refund" : "Balance owed", Money.format(Math.abs(net)) + "  (deposit − unpaid − deductions)");
            pdf.keyValues(sums);

            parties(pdf, tenancy, view);
            claims(pdf, view.claims());
            if (view.refund() != null) {
                pdf.sectionTitle("Refund");
                Map<String, String> refund = new LinkedHashMap<>();
                refund.put("Amount", Money.format(view.refund().amountPaise()));
                refund.put("Paid", view.refund().method().label() + " on " + view.refund().paidOn()
                        + (view.refund().reference() == null ? "" : " · ref " + view.refund().reference()));
                refund.put("Status", switch (view.refund().status()) {
                    case SENT -> "Recorded by the landlord, waiting for the tenants to confirm";
                    case CONFIRMED -> "Confirmed received by the tenants";
                    case NOT_RECEIVED -> "Tenants report it was not received: " + view.refund().decisionReason();
                });
                pdf.keyValues(refund);
            }
            history(pdf, view.events());
            if (view.recordHash() != null) {
                pdf.sectionTitle("Record fingerprint");
                pdf.paragraph(view.recordHash(), pdf.semibold, 8.5f, INK);
                pdf.paragraph("SHA-256 over the agreed totals and every deduction with the tenants' response, computed by "
                        + "Rentora at agreement. The agreed deductions can't be changed afterwards.", pdf.regular, 8, INK_FAINT);
            }
            PdfComposer.Verification verification = issued.newVerification();
            byte[] bytes = pdf.finish("Rentora · Deposit settlement · " + view.status().name().toLowerCase(Locale.ROOT).replace('_', ' ')
                    + " · Generated " + DATE_TIME.format(clock.instant()) + " IST", verification);
            issued.record(verification, IssuedDocuments.Kind.SETTLEMENT_STATEMENT, tenancyId, userId,
                    "Deposit settlement statement (" + view.status().name().toLowerCase(Locale.ROOT).replace('_', ' ') + ")", bytes,
                    pdf.document().getNumberOfPages());
            String slug = property.nickname().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
            return new Pdf("rentora-deposit-settlement-" + slug + "-" + FILE_DATE.format(clock.instant()) + ".pdf", bytes, verification.code());
        }
    }

    private void banner(PdfComposer pdf, SettlementView view) {
        String text = switch (view.status()) {
            case DRAFT -> "DRAFT. Not yet sent to the tenants.";
            case PROPOSED -> {
                long disputed = view.claims().stream().filter(c -> c.status() == ClaimStatus.DISPUTED).count();
                yield "PROPOSED on " + DATE_TIME.format(view.proposedAt()) + " IST. Tenants' answers due by "
                        + DATE_TIME.format(view.responseDueAt()) + " IST."
                        + (disputed > 0 ? " " + disputed + (disputed == 1 ? " deduction is" : " deductions are") + " disputed." : "");
            }
            case AGREED, REFUND_SENT -> "AGREED on " + DATE_TIME.format(view.agreedAt()) + " IST"
                    + (view.agreementBasis() == Settlement.AgreementBasis.DEADLINE_PASSED
                            ? " (deductions not answered by the deadline were treated as accepted)." : " by both sides.");
            case SETTLED -> "SETTLED. Agreed on " + DATE_TIME.format(view.agreedAt()) + " IST; the tenancy has ended.";
        };
        boolean warning = view.status() == SettlementStatus.DRAFT
                || view.claims().stream().anyMatch(c -> c.status() == ClaimStatus.DISPUTED);
        pdf.banner(text, warning ? WARNING_SOFT : SAGE_SOFT, warning ? DANGER : SAGE);
    }

    private void parties(PdfComposer pdf, Tenancy tenancy, SettlementView view) {
        pdf.sectionTitle("Parties");
        Map<String, String> rows = new LinkedHashMap<>();
        for (TenancyMember member : tenancy.getMembers()) {
            users.findById(member.getUserId()).ifPresent(u -> rows.put(
                    member.getRole() == TenancyRole.LANDLORD ? "Landlord" : "Tenant" + (rows.containsKey("Tenant") ? " " : ""),
                    TenancyMapper.displayName(u) + " · " + u.getEmail()));
        }
        rows.put("Tenancy", tenancy.terms().startDate() + " to " + (tenancy.terms().endDate() == null ? "open-ended" : tenancy.terms().endDate()));
        pdf.keyValues(rows);
    }

    private void claims(PdfComposer pdf, List<ClaimView> claims) {
        pdf.sectionTitle("Deductions");
        if (claims.isEmpty()) {
            pdf.paragraph("No deductions. The whole deposit is due back, less any unpaid rent.", pdf.semibold, 9.5f, SAGE);
            return;
        }
        for (ClaimView c : claims) {
            pdf.ensure(70);
            float top = pdf.y();
            String title = (c.position() + 1) + ". " + c.kind().label();
            pdf.write(title, pdf.semibold, 10.5f, INK, 48, top - 11);
            String amount = c.status() == ClaimStatus.WITHDRAWN ? "Withdrawn"
                    : Money.format(c.amountPaise()) + (c.amountPaise() < c.originalPaise() ? " (was " + Money.format(c.originalPaise()) + ")" : "");
            pdf.write(amount, pdf.semibold, 10, c.status() == ClaimStatus.WITHDRAWN ? INK_FAINT : INK,
                    547 - pdf.width(amount, pdf.semibold, 10), top - 11);
            pdf.space(16);
            pdf.paragraph(c.description(), pdf.regular, 9.5f, INK, 48, 499);
            Color statusColor = c.status() == ClaimStatus.DISPUTED ? DANGER : c.status().isAgreed() ? SAGE : INK_SOFT;
            pdf.paragraph(statusText(c), pdf.semibold, 8.5f, statusColor, 48, 499);
            if (c.item() != null) {
                pdf.paragraph("Evidence: move-out inspection, " + c.item().name() + " · " + c.item().roomName() + ". At move-in: "
                        + condition(c.item().before()) + (c.item().beforeNote() == null ? "" : " (" + c.item().beforeNote() + ")")
                        + ". At move-out: " + condition(c.item().after()) + (c.item().afterNote() == null ? "" : " (" + c.item().afterNote() + ")")
                        + ".", pdf.regular, 8.5f, INK_SOFT, 48, 499);
                photoRow(pdf, c.item().beforePhotos(), c.item().afterPhotos());
            }
            if (c.repair() != null) {
                pdf.paragraph("Evidence: repair #" + c.repair().number() + " " + c.repair().title()
                        + (c.repair().costPaise() == null ? "" : ", cost " + Money.format(c.repair().costPaise())
                                + (c.repair().costBorneBy() == null ? "" : " paid by " + c.repair().costBorneBy().name().toLowerCase(Locale.ROOT))),
                        pdf.regular, 8.5f, INK_SOFT, 48, 499);
            }
            pdf.space(6);
            pdf.rule(LINE);
            pdf.space(4);
        }
    }

    private static String statusText(ClaimView c) {
        return switch (c.status()) {
            case PENDING -> "Waiting for the tenants' answer";
            case ACCEPTED -> "Accepted" + (c.respondedByName() == null ? " (the landlord met the tenants' offer)" : " by " + c.respondedByName())
                    + (c.respondedAt() == null ? "" : ", " + DATE_TIME.format(c.respondedAt()) + " IST");
            case DEEMED_ACCEPTED -> "Not answered by the deadline; treated as accepted";
            case DISPUTED -> "Disputed by " + c.respondedByName() + ": \u201c" + c.responseReason() + "\u201d"
                    + (c.counterPaise() == null ? "" : " Would accept " + Money.format(c.counterPaise()) + ".");
            case WITHDRAWN -> "Withdrawn by the landlord";
        };
    }

    private static String condition(ItemCondition condition) {
        if (condition == null) {
            return "not recorded";
        }
        String name = condition.name().replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    /** Up to two move-in and two move-out photos, side by side. */
    private void photoRow(PdfComposer pdf, List<PhotoRef> before, List<PhotoRef> after) {
        List<PhotoRef> b = before.stream().limit(2).toList();
        List<PhotoRef> a = after.stream().limit(2).toList();
        if (b.isEmpty() && a.isEmpty()) {
            return;
        }
        pdf.space(4);
        pdf.ensure(THUMB + 18);
        float top = pdf.y();
        float x = 48;
        for (int i = 0; i < b.size() + a.size(); i++) {
            PhotoRef ref = i < b.size() ? b.get(i) : a.get(i - b.size());
            pdf.rect(x, top, THUMB, THUMB, PARCHMENT);
            PDImageXObject image = photoRecords.stream().map(r -> r.find(ref.id())).flatMap(Optional::stream).findFirst()
                    .map(p -> Thumbnails.of(pdf, storage, p.storageKey(), p.contentType(), 300))
                    .orElse(null);
            if (image != null) {
                float scale = Math.min(THUMB / image.getWidth(), THUMB / image.getHeight());
                float w = image.getWidth() * scale;
                float h = image.getHeight() * scale;
                pdf.image(image, x + (THUMB - w) / 2, top - (THUMB - h) / 2, w, h);
            }
            pdf.strokeRect(x, top, THUMB, THUMB, LINE);
            pdf.write(i < b.size() ? "Move-in" : "Move-out", pdf.semibold, 7, i < b.size() ? INK_SOFT : DANGER, x, top - THUMB - 10);
            x += THUMB + 10;
        }
        pdf.space(THUMB + 18);
    }

    private void history(PdfComposer pdf, List<EventView> events) {
        pdf.sectionTitle("History");
        for (EventView e : events) {
            String line = DATE_TIME.format(e.createdAt()) + " · " + e.actorName() + " · " + e.kind().name().toLowerCase(Locale.ROOT).replace('_', ' ')
                    + (e.message() == null ? "" : ": " + e.message());
            pdf.paragraph(line, pdf.regular, 8.5f, INK_SOFT, 48, 499);
            pdf.space(2);
        }
    }
}
