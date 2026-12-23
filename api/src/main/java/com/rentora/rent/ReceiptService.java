package com.rentora.rent;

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
import com.rentora.property.PropertyDetails;
import com.rentora.report.PdfComposer;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyAccess;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import com.rentora.verify.IssuedDocuments;
import java.awt.Color;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Renders a payment's receipt as a one-page PDF. A voided payment's receipt is stamped VOID. */
@Service
public class ReceiptService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH).withZone(IST);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final TenancyAccess access;
    private final PaymentRepository payments;
    private final ReceiptRepository receipts;
    private final UserRepository users;
    private final Clock clock;

    private final IssuedDocuments issued;

    public ReceiptService(TenancyAccess access, PaymentRepository payments, ReceiptRepository receipts,
            UserRepository users, Clock clock, IssuedDocuments issued) {
        this.issued = issued;
        this.access = access;
        this.payments = payments;
        this.receipts = receipts;
        this.users = users;
        this.clock = clock;
    }

    /** {@code code} is the verification code printed on the PDF. */
    public record ReceiptPdf(String filename, byte[] bytes, String code) {}

    @Transactional(readOnly = true)
    public ReceiptPdf render(UUID tenancyId, UUID paymentId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        Payment payment = payments.findById(paymentId)
                .filter(p -> p.getTenancyId().equals(tenancyId))
                .orElseThrow(PaymentService::notFound);
        Receipt receipt = receipts.findByPaymentId(paymentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No receipt", "This payment has no receipt."));
        User payer = users.findById(payment.getPayerId()).orElse(null);
        User landlord = PaymentService.landlord(tenancy).flatMap(m -> users.findById(m.getUserId())).orElse(null);
        PropertyDetails property = tenancy.getProperty().details();
        boolean voided = payment.getStatus() == PaymentStatus.VOIDED;

        try (PdfComposer pdf = new PdfComposer("Rent receipt " + receipt.getNumber(), "Rentora rent receipt")) {
            pdf.write("RENTORA · RENT RECEIPT", pdf.semibold, 8, SAGE, 48, pdf.y() - 8);
            String number = "No. " + receipt.getNumber();
            pdf.write(number, pdf.semibold, 9, INK, 547 - pdf.width(number, pdf.semibold, 9), pdf.y() - 8);
            pdf.space(18);
            pdf.paragraph(property.nickname(), pdf.serif, 22, INK);
            pdf.paragraph(Stream.of(property.addressLine1(), property.addressLine2(), property.locality(), property.city(),
                            property.state() + " " + property.pincode())
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining(", ")), pdf.regular, 10, INK_SOFT);
            pdf.space(14);

            if (voided) {
                pdf.banner("VOID. The landlord voided this payment on " + DATE_TIME.format(payment.getDecidedAt())
                        + " IST (" + payment.getDecisionReason() + "). It no longer counts towards rent paid.",
                        WARNING_SOFT, DANGER);
            }

            // The amount, large, in a tinted panel.
            float top = pdf.y();
            pdf.rect(48, top, 499, 76, voided ? PARCHMENT : SAGE_SOFT);
            pdf.write("Amount received", pdf.regular, 9, INK_SOFT, 64, top - 20);
            pdf.write(Money.format(receipt.getAmountPaise()), pdf.serif, 26, voided ? INK_FAINT : INK, 64, top - 50);
            pdf.write(IndianAmountInWords.of(receipt.getAmountPaise()), pdf.regular, 9, INK_SOFT, 64, top - 66);
            pdf.space(90);

            Map<String, String> rows = new LinkedHashMap<>();
            rows.put("Received from", TenancyMapper.displayName(payer) + " (tenant)");
            rows.put("Received by", TenancyMapper.displayName(landlord) + " (landlord)");
            rows.put("Paid on", DATE.format(payment.getPaidOn()));
            rows.put("Method", payment.getMethod() == PaymentMethod.ONLINE ? "Online (payment gateway)" : payment.getMethod().label());
            if (payment.getGatewayPaymentId() != null) {
                rows.put("Gateway payment ID", payment.getGatewayPaymentId());
            }
            if (payment.getReference() != null) {
                rows.put("Reference", payment.getReference());
            }
            rows.put("Receipt issued", DATE_TIME.format(receipt.getIssuedAt()) + " IST");
            pdf.keyValues(rows);

            pdf.sectionTitle("Applied to");
            for (Receipt.Line line : receipt.appliedLines()) {
                row(pdf, line.label(), Money.format(line.paise()), INK);
            }
            if (receipt.getAdvancePaise() > 0) {
                row(pdf, "Advance (applied to future charges)", Money.format(receipt.getAdvancePaise()), INK);
            }
            pdf.rule(LINE);
            row(pdf, "Total", Money.format(receipt.getAmountPaise()), INK);
            pdf.space(18);

            pdf.paragraph("Issued by Rentora on behalf of the landlord. Each payment is recorded once in the tenancy's "
                    + "double-entry ledger; the full statement is available to everyone in the tenancy in the app "
                    + "(Rent tab).", pdf.regular, 8.5f, INK_FAINT);
            PdfComposer.Verification verification = issued.newVerification();
            byte[] bytes = pdf.finish("Rentora · Receipt " + receipt.getNumber() + " · Generated "
                    + DATE_TIME.format(clock.instant()) + " IST", verification);
            issued.record(verification, IssuedDocuments.Kind.RENT_RECEIPT, tenancyId, userId,
                    "Rent receipt " + receipt.getNumber() + (voided ? " (voided)" : ""), bytes, pdf.document().getNumberOfPages());
            return new ReceiptPdf("rentora-receipt-" + receipt.getNumber().toLowerCase(Locale.ROOT) + ".pdf", bytes, verification.code());
        }
    }

    private static void row(PdfComposer pdf, String label, String amount, Color color) {
        pdf.ensure(18);
        float top = pdf.y();
        pdf.write(label, pdf.regular, 10, color, 48, top - 12);
        pdf.write(amount, pdf.semibold, 10, color, 547 - pdf.width(amount, pdf.semibold, 10), top - 12);
        pdf.space(18);
    }
}
