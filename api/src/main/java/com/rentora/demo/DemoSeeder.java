package com.rentora.demo;

import com.rentora.agreement.AgreementService;
import com.rentora.agreement.AgreementViews.TextRequest;
import com.rentora.audit.AuditLog;
import com.rentora.inspection.InspectionService;
import com.rentora.inspection.InspectionType;
import com.rentora.inspection.InspectionViews.InspectionDetail;
import com.rentora.inspection.InspectionViews.ItemView;
import com.rentora.inspection.InspectionViews.RoomGroup;
import com.rentora.inspection.InspectionViews.UpdateItemRequest;
import com.rentora.inspection.ItemCondition;
import com.rentora.inspection.PhotoService;
import com.rentora.inspection.SignoffService;
import com.rentora.property.PropertyType;
import com.rentora.property.RoomTemplates;
import com.rentora.rent.PaymentMethod;
import com.rentora.rent.PaymentService;
import com.rentora.rent.RentViews.OfflinePaymentRequest;
import com.rentora.repair.CostBorneBy;
import com.rentora.repair.RepairCategory;
import com.rentora.repair.RepairService;
import com.rentora.repair.RepairUrgency;
import com.rentora.repair.RepairViews.RaiseRequest;
import com.rentora.repair.RepairViews.ResolveRequest;
import com.rentora.repair.RepairViews.TicketDetail;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyRepository;
import com.rentora.tenancy.TenancyRequests.CreateTenancyRequest;
import com.rentora.tenancy.TenancyRequests.PropertyRequest;
import com.rentora.tenancy.TenancyRequests.TermsRequest;
import com.rentora.tenancy.TenancyRole;
import com.rentora.tenancy.TenancyService;
import com.rentora.tenancy.TenancyViews.TenancyDetail;
import java.awt.Color;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Fills a new sandbox with a lived-in tenancy, through the same services real users go through, so every
 * fingerprint, ledger entry and notification is exactly what the product would produce:
 *
 * <ul>
 *   <li>a confirmed tenancy that started four months ago, rent ₹28,000, deposit ₹84,000;
 *   <li>a signed and locked move-in inspection with photos and a few noted defects;
 *   <li>the deposit and every past month's rent paid, and this month reported by the tenant, waiting for the
 *       landlord to confirm;
 *   <li>an open repair (with a photo and a reply) and a fixed one;
 *   <li>a rental agreement, explained by the built-in reader, with a question asked.
 * </ul>
 */
@Component
class DemoSeeder {

    static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    static final long RENT = 2_800_000;
    static final long DEPOSIT = 8_400_000;

    private final TenancyService tenancies;
    private final TenancyRepository tenancyRepository;
    private final AuditLog audit;
    private final InspectionService inspections;
    private final PhotoService photos;
    private final SignoffService signoffs;
    private final PaymentService payments;
    private final RepairService repairs;
    private final AgreementService agreements;
    private final Clock clock;

    DemoSeeder(TenancyService tenancies, TenancyRepository tenancyRepository, AuditLog audit, InspectionService inspections,
            PhotoService photos, SignoffService signoffs, PaymentService payments, RepairService repairs,
            AgreementService agreements, Clock clock) {
        this.tenancies = tenancies;
        this.tenancyRepository = tenancyRepository;
        this.audit = audit;
        this.inspections = inspections;
        this.photos = photos;
        this.signoffs = signoffs;
        this.payments = payments;
        this.repairs = repairs;
        this.agreements = agreements;
        this.clock = clock;
    }

    /** Seeds the sandbox of {@code tenant} and {@code landlord}; returns the tenancy. Runs in the caller's transaction. */
    UUID seed(UUID tenant, UUID landlord) {
        LocalDate today = LocalDate.now(clock.withZone(INDIA));
        LocalDate start = today.withDayOfMonth(1).minusMonths(4);
        UUID tenancyId = tenancy(tenant, landlord, start);
        moveIn(tenancyId, tenant, landlord);
        rent(tenancyId, tenant, landlord, start, today);
        repairs(tenancyId, tenant, landlord);
        agreement(tenancyId, tenant);
        return tenancyId;
    }

    private UUID tenancy(UUID tenant, UUID landlord, LocalDate start) {
        TenancyDetail created = tenancies.create(tenant, new CreateTenancyRequest(
                new PropertyRequest("Indiranagar 2BHK (demo)", "Flat 302, Lakeview Residency", "12th Main Road", "Indiranagar",
                        "Bengaluru", "Karnataka", "560038", PropertyType.APARTMENT),
                new TermsRequest(RENT, DEPOSIT, 5, start, start.plusMonths(11).minusDays(1), 30),
                TenancyRole.TENANT, RoomTemplates.Layout.BHK_2));
        // The landlord joins as an invite would make them (invites themselves are switched off in sandboxes).
        Tenancy tenancy = tenancyRepository.findById(created.id()).orElseThrow();
        tenancy.addMember(landlord, TenancyRole.LANDLORD, clock.instant());
        audit.record(tenancy.getId(), landlord, "MEMBER_JOINED", "Ravi Kumar joined as landlord");
        tenancyRepository.flush();
        tenancies.confirm(created.id(), landlord, created.termsVersion());
        return created.id();
    }

    /** Most things good, a few honest defects, photos of the notable ones; the landlord accepts and signs. */
    private void moveIn(UUID tenancyId, UUID tenant, UUID landlord) {
        InspectionDetail detail = inspections.start(tenancyId, tenant, InspectionType.MOVE_IN);
        UUID inspectionId = detail.summary().id();
        // Keyed "Room/Item", using the 2 BHK template's names.
        Map<String, Defect> defects = Map.of(
                "Entrance, meters and keys/Main door and lock", new Defect(ItemCondition.GOOD, "Two keys and one access card handed over.",
                        DemoImages.Subject.DOOR, new Color(0xEA, 0xE2, 0xD2)),
                "Living room/Walls and paint", new Defect(ItemCondition.WORN, "Two small paint chips near the switchboard.",
                        DemoImages.Subject.WALL, new Color(0xE8, 0xDF, 0xCC)),
                "Living room/Floor", new Defect(ItemCondition.DAMAGED, "One cracked floor tile by the balcony door.",
                        DemoImages.Subject.FLOOR, new Color(0xE6, 0xE0, 0xD3)),
                "Living room/Windows and grills", new Defect(ItemCondition.GOOD, "Glass intact, both latches work.",
                        DemoImages.Subject.WINDOW, new Color(0xDD, 0xE6, 0xE3)),
                "Kitchen/Taps", new Defect(ItemCondition.WORN, "Tap drips slowly when fully closed.",
                        DemoImages.Subject.SINK, new Color(0xE5, 0xE1, 0xD6)),
                "Bedroom 1/Walls and paint", new Defect(ItemCondition.WORN, "Hairline crack above the window.",
                        DemoImages.Subject.WALL, new Color(0xE3, 0xE6, 0xDA)));
        int photosAdded = 0;
        for (RoomGroup room : detail.rooms()) {
            for (ItemView item : room.items()) {
                Defect defect = defects.get(room.name() + "/" + item.name());
                if (defect == null) {
                    inspections.updateItem(tenancyId, inspectionId, item.id(), tenant, new UpdateItemRequest(ItemCondition.GOOD, null));
                    continue;
                }
                inspections.updateItem(tenancyId, inspectionId, item.id(), tenant, new UpdateItemRequest(defect.condition(), defect.note()));
                photos.upload(tenancyId, inspectionId, item.id(), tenant,
                        new BytesFile("demo-" + (photosAdded + 1) + ".jpg", "image/jpeg", DemoImages.photo(defect.subject(), defect.wall())));
                photosAdded++;
            }
        }
        inspections.complete(tenancyId, inspectionId, tenant);
        signoffs.acceptRemaining(tenancyId, inspectionId, landlord);
        signoffs.sign(tenancyId, inspectionId, landlord);
    }

    private record Defect(ItemCondition condition, String note, DemoImages.Subject subject, Color wall) {}

    private void rent(UUID tenancyId, UUID tenant, UUID landlord, LocalDate start, LocalDate today) {
        payments.recordOffline(tenancyId, landlord, new OfflinePaymentRequest(DEPOSIT, PaymentMethod.BANK_TRANSFER,
                start.minusDays(3), tenant, "NEFT N23847102", "Security deposit"));
        List<PaymentMethod> methods = List.of(PaymentMethod.UPI, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER, PaymentMethod.UPI);
        LocalDate month = start;
        int i = 0;
        while (month.withDayOfMonth(1).isBefore(today.withDayOfMonth(1))) {
            payments.recordOffline(tenancyId, landlord, new OfflinePaymentRequest(RENT, methods.get(i % methods.size()),
                    month.withDayOfMonth(Math.min(3 + i, 5)), tenant, "UPI 4" + (10_293_847 + i * 7919), null));
            month = month.plusMonths(1);
            i++;
        }
        // This month: reported by the tenant, waiting for the landlord. Something for the landlord to do.
        payments.recordOffline(tenancyId, tenant, new OfflinePaymentRequest(RENT, PaymentMethod.UPI, today, null,
                "UPI 4" + (20_481_920 + today.getMonthValue()), "Rent for " + today.getMonth().getDisplayName(
                        TextStyle.FULL, Locale.ENGLISH)));
    }

    private void repairs(UUID tenancyId, UUID tenant, UUID landlord) {
        TicketDetail fan = repairs.raise(tenancyId, tenant, new RaiseRequest("Bedroom ceiling fan is noisy",
                "The fan in the main bedroom makes a grinding noise at speeds 3 and above.", RepairCategory.ELECTRICAL,
                RepairUrgency.LOW, "Bedroom 1"));
        UUID fanId = fan.summary().id();
        repairs.start(tenancyId, fanId, landlord, "An electrician will look at it on Tuesday evening.");
        repairs.resolve(tenancyId, fanId, landlord, new ResolveRequest("Replaced the fan's capacitor.", 120_000L, CostBorneBy.LANDLORD));
        repairs.close(tenancyId, fanId, tenant, "Quiet now, thank you!");

        TicketDetail sink = repairs.raise(tenancyId, tenant, new RaiseRequest("Kitchen sink is leaking",
                "Water collects under the sink after every wash. The pipe joint below the basin seems loose.",
                RepairCategory.PLUMBING, RepairUrgency.NORMAL, "Kitchen"));
        UUID sinkId = sink.summary().id();
        repairs.addPhoto(tenancyId, sinkId, tenant, new BytesFile("sink.jpg", "image/jpeg",
                DemoImages.photo(DemoImages.Subject.SINK, new Color(0xE5, 0xE1, 0xD6))));
        repairs.acknowledge(tenancyId, sinkId, landlord, "Thanks for the photo. A plumber can come on Saturday morning.");
    }

    private void agreement(UUID tenancyId, UUID tenant) {
        agreements.uploadText(tenancyId, tenant, new TextRequest("Leave and licence agreement", AGREEMENT));
        agreements.analyze(tenancyId, tenant);
        agreements.ask(tenancyId, tenant, "Can the landlord deduct painting charges from my deposit?");
    }

    /** A fictional agreement, written to exercise the explainer: terms that match, and clauses worth a warning. */
    static final String AGREEMENT = """
            LEAVE AND LICENCE AGREEMENT

            This agreement is made at Bengaluru between Ravi Kumar (the Licensor) and Asha Rao (the Licensee) for the \
            premises at Flat 302, Lakeview Residency, 12th Main Road, Indiranagar, Bengaluru 560038.

            1. Term. The licence is for a period of eleven (11) months from the date of commencement, with a lock-in \
            period of six (6) months. If the Licensee leaves during the lock-in period, the rent for the remaining \
            lock-in months shall be payable.

            2. Rent. The monthly rent is Rs. 28,000 (Rupees Twenty Eight Thousand only), payable on or before the 5th \
            day of every month by bank transfer or UPI.

            3. Security deposit. The Licensee has paid an interest-free refundable security deposit of Rs. 84,000 \
            (Rupees Eighty Four Thousand only), to be refunded at the end of the licence after deducting unpaid rent \
            or charges.

            4. Maintenance. Society maintenance charges are included in the rent. Electricity and water are payable \
            by the Licensee as per actual bills.

            5. Escalation. On renewal the rent shall increase by 5% per annum.

            6. Notice. Either party may end this licence by giving one (1) month's written notice.

            7. Painting and cleaning. At the time of vacating, one month's rent shall be deducted from the deposit \
            towards painting and cleaning charges, irrespective of the condition of the premises.

            8. Late payment. If rent is not paid by the due date, a late fee of Rs. 500 per day shall be charged.

            9. Use. The premises shall be used for residential purposes only and shall not be sublet.
            """;
}
