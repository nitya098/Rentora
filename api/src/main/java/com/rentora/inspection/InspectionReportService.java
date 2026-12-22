package com.rentora.inspection;

import static com.rentora.report.PdfComposer.DANGER;
import static com.rentora.report.PdfComposer.INK;
import static com.rentora.report.PdfComposer.INK_FAINT;
import static com.rentora.report.PdfComposer.INK_SOFT;
import static com.rentora.report.PdfComposer.LINE;
import static com.rentora.report.PdfComposer.PARCHMENT;
import static com.rentora.report.PdfComposer.SAGE;
import static com.rentora.report.PdfComposer.SAGE_SOFT;
import static com.rentora.report.PdfComposer.WARNING;
import static com.rentora.report.PdfComposer.WARNING_SOFT;

import com.rentora.common.money.Money;
import com.rentora.property.PropertyDetails;
import com.rentora.report.PdfComposer;
import com.rentora.storage.PhotoStorage;
import com.rentora.tenancy.Tenancy;
import com.rentora.tenancy.TenancyAccess;
import com.rentora.tenancy.TenancyMapper;
import com.rentora.tenancy.TenancyMember;
import com.rentora.tenancy.TenancyRole;
import com.rentora.tenancy.TenancyTerms;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Renders the inspection as a PDF both sides can keep: parties and signatures, the record fingerprint,
 * every item with its condition, notes, reviews and photo thumbnails (each with its own fingerprint and
 * receive time), and any amendments. Before locking, every page says DRAFT.
 */
@Service
public class InspectionReportService {

    private static final Logger log = LoggerFactory.getLogger(InspectionReportService.class);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH).withZone(IST);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final int THUMBS_PER_ROW = 4;
    private static final float THUMB_GAP = 8;

    private final InspectionService inspections;
    private final TenancyAccess access;
    private final AmendmentRepository amendments;
    private final UserRepository users;
    private final PhotoStorage storage;
    private final Clock clock;
    private final InspectionRepository repository;

    public InspectionReportService(InspectionService inspections, TenancyAccess access,
            AmendmentRepository amendments, UserRepository users, PhotoStorage storage, Clock clock,
            InspectionRepository repository) {
        this.repository = repository;
        this.inspections = inspections;
        this.access = access;
        this.amendments = amendments;
        this.users = users;
        this.storage = storage;
        this.clock = clock;
    }

    public record Report(String filename, byte[] bytes) {}

    @Transactional(readOnly = true)
    public Report generate(UUID tenancyId, UUID inspectionId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        Inspection inspection = inspections.load(tenancyId, inspectionId, userId);
        List<Amendment> notes = amendments.findByInspectionIdOrderByCreatedAtAsc(inspection.getId());
        Inspection moveIn = inspection.getType() == InspectionType.MOVE_OUT
                ? repository.findByTenancyIdAndType(tenancyId, InspectionType.MOVE_IN).orElse(null)
                : null;
        Map<UUID, InspectionItem> baseline = moveIn == null ? Map.of()
                : moveIn.getItems().stream().collect(Collectors.toMap(InspectionItem::getId, Function.identity()));
        Map<UUID, User> people = users.findAllById(Stream.of(
                        tenancy.getMembers().stream().map(TenancyMember::getUserId),
                        inspection.getItems().stream().flatMap(i -> Stream.concat(
                                Stream.concat(Stream.of(i.getUpdatedBy()), i.getPhotos().stream().map(InspectionPhoto::getUploadedBy)),
                                i.getReviews().stream().map(ItemReview::getReviewerId))),
                        baseline.values().stream().flatMap(i -> i.getPhotos().stream().map(InspectionPhoto::getUploadedBy)),
                        notes.stream().map(Amendment::getAuthorId),
                        Stream.of(inspection.getStartedBy(), inspection.getCompletedBy()))
                .flatMap(Function.identity())
                .filter(Objects::nonNull)
                .distinct()
                .toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));

        PropertyDetails property = tenancy.getProperty().details();
        boolean locked = inspection.getStatus() == InspectionStatus.LOCKED;
        String kind = InspectionService.label(inspection.getType());
        String title = (moveIn == null ? "Move-in" : "Move-out") + " inspection: " + property.nickname();
        try (PdfComposer pdf = new PdfComposer(title, "Rentora inspection report")) {
            header(pdf, inspection, property, locked);
            summary(pdf, inspection, tenancy.terms());
            parties(pdf, inspection, tenancy, people);
            fingerprint(pdf, inspection, locked);
            if (moveIn != null) {
                changes(pdf, inspection, moveIn, baseline);
            }
            rooms(pdf, inspection, people, baseline);
            amendmentsSection(pdf, inspection, notes, people);
            String footer = "Rentora · " + (locked ? "Locked record " + inspection.getRecordHash().substring(0, 16) + "…" : "DRAFT")
                    + " · Generated " + DATE_TIME.format(clock.instant()) + " IST";
            byte[] bytes = pdf.finish(footer);
            String slug = property.nickname().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
            String filename = "rentora-" + kind + "-" + (slug.isEmpty() ? "inspection" : slug) + (locked ? "" : "-draft") + "-"
                    + LocalDate.ofInstant(clock.instant(), IST) + ".pdf";
            return new Report(filename, bytes);
        }
    }

    // ---- sections ----

    private void header(PdfComposer pdf, Inspection inspection, PropertyDetails property, boolean locked) {
        pdf.write("RENTORA · " + InspectionService.label(inspection.getType()).toUpperCase(Locale.ROOT) + " INSPECTION REPORT",
                pdf.semibold, 8, SAGE, 48, pdf.y() - 8);
        pdf.space(18);
        pdf.paragraph(property.nickname(), pdf.serif, 24, INK);
        String address = Stream.of(property.addressLine1(), property.addressLine2(), property.locality(), property.city(),
                        property.state() + " " + property.pincode())
                .filter(Objects::nonNull)
                .collect(Collectors.joining(", "));
        pdf.paragraph(address, pdf.regular, 10, INK_SOFT);
        pdf.space(10);
        String banner = switch (inspection.getStatus()) {
            case LOCKED -> "Locked on " + DATE_TIME.format(inspection.getLockedAt())
                    + " IST. This record can no longer be changed; later corrections appear under Amendments.";
            case COMPLETED -> "DRAFT. Completed and waiting for review and signatures (due "
                    + DATE_TIME.format(inspection.getReviewDeadline()) + " IST). Don't rely on this version.";
            case IN_PROGRESS -> "DRAFT. The walkthrough is still in progress. Don't rely on this version.";
        };
        banner(pdf, banner, locked ? SAGE_SOFT : WARNING_SOFT, locked ? SAGE : WARNING);
    }

    private void summary(PdfComposer pdf, Inspection inspection, TenancyTerms terms) {
        long flagged = inspection.getItems().stream()
                .filter(i -> i.getCondition() != ItemCondition.GOOD && i.getCondition() != ItemCondition.NOT_APPLICABLE)
                .count();
        long disputed = inspection.getItems().stream()
                .filter(i -> i.getReviews().stream().anyMatch(r -> r.getDecision() == ReviewDecision.DISPUTED))
                .count();
        int photos = inspection.getItems().stream().mapToInt(i -> i.getPhotos().size()).sum();
        sectionTitle(pdf, "Summary");
        Map<String, String> rows = new LinkedHashMap<>();
        rows.put("Items recorded", String.valueOf(inspection.getItems().size()));
        rows.put("Worn, damaged or missing", String.valueOf(flagged));
        rows.put("Disputed by a reviewer", String.valueOf(disputed));
        rows.put("Photos", String.valueOf(photos));
        rows.put("Inspection started", DATE_TIME.format(inspection.getStartedAt()) + " IST");
        if (inspection.getCompletedAt() != null) {
            rows.put("Walkthrough completed", DATE_TIME.format(inspection.getCompletedAt()) + " IST");
        }
        rows.put("Tenancy starts", DATE.format(terms.startDate()));
        rows.put("Security deposit", Money.format(terms.securityDepositPaise()));
        keyValues(pdf, rows);
    }

    private void parties(PdfComposer pdf, Inspection inspection, Tenancy tenancy, Map<UUID, User> people) {
        sectionTitle(pdf, "Parties and signatures");
        for (TenancyMember member : tenancy.getMembers()) {
            User user = people.get(member.getUserId());
            Signoff signoff = inspection.getSignoffs().stream()
                    .filter(s -> s.getUserId().equals(member.getUserId()))
                    .findFirst()
                    .orElse(null);
            String status;
            Color color;
            if (signoff == null) {
                status = inspection.getStatus() == InspectionStatus.IN_PROGRESS ? "Not yet asked to sign" : "Awaiting signature";
                color = WARNING;
            } else if (signoff.getOutcome() == SignoffOutcome.SIGNED) {
                status = "Signed " + DATE_TIME.format(signoff.getSignedAt()) + " IST"
                        + (member.getUserId().equals(inspection.getCompletedBy()) ? " (completed the walkthrough)" : "");
                color = SAGE;
            } else {
                status = "No response by the review deadline (not treated as agreement)";
                color = DANGER;
            }
            pdf.ensure(36);
            float top = pdf.y();
            pdf.write(TenancyMapper.displayName(user), pdf.semibold, 10, INK, 48, top - 10);
            pdf.write(roleLabel(member.getRole()) + (user != null ? " · " + user.getEmail() : ""), pdf.regular, 8.5f, INK_SOFT, 48, top - 23);
            pdf.paragraph(status, pdf.regular, 9, color, 300, 247);
            pdf.space(Math.max(0, 30 - (top - pdf.y())));
        }
        pdf.space(6);
    }

    private void fingerprint(PdfComposer pdf, Inspection inspection, boolean locked) {
        if (!locked) {
            return;
        }
        sectionTitle(pdf, "Record fingerprint");
        pdf.paragraph(inspection.getRecordHash(), pdf.semibold, 9, INK);
        pdf.paragraph("SHA-256 computed by Rentora when the inspection was locked, over every item, condition, note, "
                + "photo fingerprint, review and signature below. Anyone in the tenancy can re-check it in the app "
                + "(Inspection → Verify integrity). Each photo also carries its own SHA-256 fingerprint and the time "
                + "Rentora received it.", pdf.regular, 8.5f, INK_SOFT);
        pdf.space(8);
    }

    /** Move-out only: every item that is worse than at move-in, before and after, up front. */
    private void changes(PdfComposer pdf, Inspection inspection, Inspection moveIn, Map<UUID, InspectionItem> baseline) {
        sectionTitle(pdf, "Changes since move-in");
        pdf.paragraph("Compared item by item with the move-in record" + (moveIn.getRecordHash() != null
                ? " locked on " + DATE_TIME.format(moveIn.getLockedAt()) + " IST (fingerprint "
                        + moveIn.getRecordHash().substring(0, 16) + "…)"
                : "") + ". Conditions rank Good < Worn < Damaged / Not working < Missing.", pdf.regular, 8.5f, INK_SOFT);
        pdf.space(6);
        List<InspectionItem> worse = inspection.getItems().stream()
                .filter(i -> InspectionMapper.change(i, baseline) == ItemChange.WORSE)
                .toList();
        if (worse.isEmpty()) {
            pdf.paragraph("No item is in a worse condition than at move-in.", pdf.semibold, 9.5f, SAGE);
            pdf.space(6);
            return;
        }
        for (InspectionItem item : worse) {
            InspectionItem before = baseline.get(item.getBaselineItemId());
            pdf.ensure(18);
            float top = pdf.y();
            pdf.write(truncate(pdf, item.getName() + " · " + item.getRoomName(), 300), pdf.semibold, 9.5f, INK, 48, top - 10);
            String delta = conditionLabel(before.getCondition()) + "  →  " + conditionLabel(item.getCondition());
            pdf.write(delta, pdf.semibold, 9, DANGER, 547 - pdf.width(delta, pdf.semibold, 9), top - 10);
            pdf.space(16);
        }
        pdf.space(6);
    }

    private void rooms(PdfComposer pdf, Inspection inspection, Map<UUID, User> people, Map<UUID, InspectionItem> baseline) {
        Map<String, List<InspectionItem>> byRoom = new LinkedHashMap<>();
        inspection.getItems().forEach(i -> byRoom.computeIfAbsent(i.getRoomName(), k -> new ArrayList<>()).add(i));
        for (Map.Entry<String, List<InspectionItem>> room : byRoom.entrySet()) {
            // Keep the room heading with its first item (and that item's first row of photos).
            pdf.ensure(room.getValue().get(0).getPhotos().isEmpty() ? 80 : 80 + photoRowHeight());
            sectionTitle(pdf, room.getKey());
            for (InspectionItem item : room.getValue()) {
                item(pdf, item, people, baseline);
            }
        }
    }

    private void item(PdfComposer pdf, InspectionItem item, Map<UUID, User> people, Map<UUID, InspectionItem> baseline) {
        // Keep an item's heading on the same page as its first row of photos.
        pdf.ensure(item.getPhotos().isEmpty() ? 40 : 40 + photoRowHeight());
        float top = pdf.y();
        String name = item.getName() + (item.getQuantity() > 1 ? " × " + item.getQuantity() : "");
        pdf.paragraph(name, pdf.semibold, 10, INK, 48, 340);
        String condition = conditionLabel(item.getCondition());
        pdf.write(condition, pdf.semibold, 9, conditionColor(item.getCondition()),
                547 - pdf.width(condition, pdf.semibold, 9), top - 10);
        if (item.getNote() != null) {
            pdf.paragraph(item.getNote(), pdf.regular, 9, INK_SOFT, 48, 499);
        }
        if (item.getUpdatedBy() != null && item.getUpdatedAt() != null) {
            pdf.paragraph("Recorded by " + TenancyMapper.displayName(people.get(item.getUpdatedBy())) + ", "
                    + DATE_TIME.format(item.getUpdatedAt()) + " IST", pdf.regular, 7.5f, INK_FAINT, 48, 499);
        }
        for (ItemReview review : item.getReviews()) {
            String reviewer = TenancyMapper.displayName(people.get(review.getReviewerId()));
            if (review.getDecision() == ReviewDecision.DISPUTED) {
                pdf.space(2);
                pdf.paragraph("Disputed by " + reviewer + ": " + review.getComment(), pdf.semibold, 9, DANGER, 48, 499);
            } else {
                pdf.paragraph("Accepted by " + reviewer, pdf.regular, 7.5f, SAGE, 48, 499);
            }
        }
        InspectionItem before = item.getBaselineItemId() == null ? null : baseline.get(item.getBaselineItemId());
        ItemChange change = item.getInspection().getType() == InspectionType.MOVE_OUT ? InspectionMapper.change(item, baseline) : null;
        if (change == ItemChange.NEW) {
            pdf.paragraph("Not on the move-in record (added at move-out)", pdf.regular, 8.5f, INK_SOFT, 48, 499);
        } else if (before != null) {
            String text = "At move-in: " + conditionLabel(before.getCondition())
                    + (before.getNote() != null ? ". " + before.getNote() : "")
                    + switch (change) {
                        case WORSE -> "  (worse now)";
                        case BETTER -> "  (better now)";
                        default -> "";
                    };
            pdf.paragraph(text, change == ItemChange.WORSE ? pdf.semibold : pdf.regular, 8.5f,
                    change == ItemChange.WORSE ? DANGER : INK_SOFT, 48, 499);
            if (change == ItemChange.WORSE && !before.getPhotos().isEmpty()) {
                pdf.space(2);
                pdf.paragraph("Move-in photos", pdf.semibold, 7.5f, INK_SOFT, 48, 499);
                photos(pdf, before.getPhotos(), people);
                pdf.paragraph("Move-out photos", pdf.semibold, 7.5f, INK_SOFT, 48, 499);
            }
        }
        photos(pdf, item.getPhotos(), people);
        pdf.space(4);
        pdf.rule(LINE);
    }

    private static float photoRowHeight() {
        return (499 - THUMB_GAP * (THUMBS_PER_ROW - 1)) / THUMBS_PER_ROW + 40;
    }

    private void photos(PdfComposer pdf, List<InspectionPhoto> photos, Map<UUID, User> people) {
        if (photos.isEmpty()) {
            return;
        }
        float size = (499 - THUMB_GAP * (THUMBS_PER_ROW - 1)) / THUMBS_PER_ROW;
        float captionHeight = 30;
        pdf.space(6);
        for (int start = 0; start < photos.size(); start += THUMBS_PER_ROW) {
            pdf.ensure(size + captionHeight);
            float top = pdf.y();
            for (int i = start; i < Math.min(start + THUMBS_PER_ROW, photos.size()); i++) {
                InspectionPhoto photo = photos.get(i);
                float x = 48 + (i - start) * (size + THUMB_GAP);
                PDImageXObject image = thumbnail(pdf, photo);
                pdf.rect(x, top, size, size, PARCHMENT);
                if (image != null) {
                    float scale = Math.min(size / image.getWidth(), size / image.getHeight());
                    float w = image.getWidth() * scale;
                    float h = image.getHeight() * scale;
                    pdf.image(image, x + (size - w) / 2, top - (size - h) / 2, w, h);
                } else {
                    pdf.write("Photo not shown here", pdf.regular, 7, INK_FAINT, x + 6, top - size / 2);
                }
                pdf.strokeRect(x, top, size, size, LINE);
                String label = (photo.getPurpose() == PhotoPurpose.DISPUTE ? "Dispute photo · " : "")
                        + TenancyMapper.displayName(people.get(photo.getUploadedBy()));
                pdf.write(truncate(pdf, label, size), pdf.regular, 6.5f, INK_SOFT, x, top - size - 9);
                pdf.write(DATE_TIME.format(photo.getReceivedAt()) + " IST", pdf.regular, 6.5f, INK_FAINT, x, top - size - 17);
                pdf.write("SHA-256 " + photo.getSha256().substring(0, 16) + "…", pdf.regular, 6.5f, INK_FAINT, x, top - size - 25);
            }
            pdf.space(size + captionHeight + 4);
        }
    }

    private void amendmentsSection(PdfComposer pdf, Inspection inspection, List<Amendment> notes, Map<UUID, User> people) {
        if (notes.isEmpty()) {
            return;
        }
        Map<UUID, InspectionItem> items = inspection.getItems().stream()
                .collect(Collectors.toMap(InspectionItem::getId, Function.identity()));
        pdf.ensure(60);
        sectionTitle(pdf, "Amendments after locking");
        pdf.paragraph("Added after the record was locked. They don't change the original entries above.",
                pdf.regular, 8.5f, INK_SOFT);
        pdf.space(4);
        for (Amendment note : notes) {
            InspectionItem item = note.getItemId() == null ? null : items.get(note.getItemId());
            pdf.paragraph(TenancyMapper.displayName(people.get(note.getAuthorId())) + ", " + DATE_TIME.format(note.getCreatedAt())
                    + " IST" + (item != null ? " · about " + item.getName() + " (" + item.getRoomName() + ")" : ""),
                    pdf.semibold, 8.5f, INK);
            pdf.paragraph(note.getText(), pdf.regular, 9, INK_SOFT);
            pdf.space(6);
        }
    }

    // ---- helpers ----

    private void sectionTitle(PdfComposer pdf, String title) {
        pdf.sectionTitle(title);
    }

    private void keyValues(PdfComposer pdf, Map<String, String> rows) {
        pdf.keyValues(rows);
    }

    private void banner(PdfComposer pdf, String text, Color background, Color color) {
        pdf.banner(text, background, color);
    }

    private PDImageXObject thumbnail(PdfComposer pdf, InspectionPhoto photo) {
        if ("image/webp".equals(photo.getContentType())) {
            return null; // the JDK can't decode WebP
        }
        try (InputStream in = storage.open(photo.getStorageKey())) {
            BufferedImage original = ImageIO.read(in);
            if (original == null) {
                return null;
            }
            int max = 480;
            double scale = Math.min(1.0, (double) max / Math.max(original.getWidth(), original.getHeight()));
            int w = Math.max(1, (int) Math.round(original.getWidth() * scale));
            int h = Math.max(1, (int) Math.round(original.getHeight() * scale));
            BufferedImage small = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = small.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, w, h);
            g.drawImage(original, 0, 0, w, h, null);
            g.dispose();
            return JPEGFactory.createFromImage(pdf.document(), small, 0.8f);
        } catch (IOException | RuntimeException e) {
            log.warn("Could not add photo {} to report", photo.getId(), e);
            return null;
        }
    }

    private static String truncate(PdfComposer pdf, String text, float width) {
        String result = text;
        while (result.length() > 3 && pdf.width(result, pdf.regular, 6.5f) > width) {
            result = result.substring(0, result.length() - 2);
        }
        return result.equals(text) ? text : result + "…";
    }

    private static String roleLabel(TenancyRole role) {
        return role == TenancyRole.LANDLORD ? "Landlord" : "Tenant";
    }

    static String conditionLabel(ItemCondition condition) {
        return switch (condition) {
            case NOT_CHECKED -> "Not checked";
            case GOOD -> "Good";
            case WORN -> "Worn";
            case DAMAGED -> "Damaged";
            case NOT_WORKING -> "Not working";
            case MISSING -> "Missing";
            case NOT_APPLICABLE -> "Not applicable";
        };
    }

    private static Color conditionColor(ItemCondition condition) {
        return switch (condition) {
            case GOOD -> SAGE;
            case WORN -> WARNING;
            case DAMAGED, NOT_WORKING, MISSING -> DANGER;
            default -> INK_FAINT;
        };
    }
}
