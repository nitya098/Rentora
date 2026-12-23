package com.rentora.inspection;

import com.rentora.common.security.Hashing;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * A single SHA-256 over everything a locked inspection says: every item, condition, note, photo
 * fingerprint, review and signature, in a fixed order. It is printed on the report and stored at lock
 * time; recomputing it later and comparing shows whether anything changed.
 */
final class RecordFingerprint {

    private RecordFingerprint() {}

    static String of(Inspection inspection) {
        return Hashing.sha256Hex(canonical(inspection));
    }

    static String canonical(Inspection i) {
        StringBuilder out = new StringBuilder();
        line(out, "inspection", i.getId(), i.getType(), i.getTenancyId(), t(i.getStartedAt()), i.getStartedBy(),
                t(i.getCompletedAt()), i.getCompletedBy());
        List<InspectionItem> items = i.getItems().stream()
                .sorted(Comparator.comparingInt(InspectionItem::getRoomPosition).thenComparingInt(InspectionItem::getPosition)
                        .thenComparing(item -> item.getId().toString()))
                .toList();
        for (InspectionItem item : items) {
            line(out, "item", item.getId(), item.getRoomName(), item.getName(), item.getCategory(), item.getQuantity(),
                    item.getCondition(), item.getNote(), item.getUpdatedBy(), t(item.getUpdatedAt()));
            if (item.getBaselineItemId() != null) {
                // Move-out only, so move-in fingerprints computed before M6 are unchanged.
                line(out, "baseline", item.getBaselineItemId());
            }
            item.getPhotos().stream()
                    .sorted(Comparator.comparing((InspectionPhoto p) -> p.getId().toString()))
                    .forEach(p -> line(out, "photo", p.getId(), p.getSha256(), p.getSizeBytes(), t(p.getReceivedAt()),
                            p.getPurpose(), p.getUploadedBy()));
            item.getReviews().stream()
                    .sorted(Comparator.comparing((ItemReview r) -> r.getReviewerId().toString()))
                    .forEach(r -> line(out, "review", r.getReviewerId(), r.getDecision(), r.getComment(), t(r.getDecidedAt())));
        }
        i.getSignoffs().stream()
                .filter(s -> s.getOutcome() == SignoffOutcome.SIGNED)
                .sorted(Comparator.comparing((Signoff s) -> s.getUserId().toString()))
                .forEach(s -> line(out, "signoff", s.getUserId(), s.getRole(), t(s.getSignedAt())));
        return out.toString();
    }

    /** Timestamps at the database's precision (microseconds), so a reloaded record hashes the same. */
    private static String t(Instant instant) {
        return instant == null ? null : instant.truncatedTo(ChronoUnit.MICROS).toString();
    }

    private static void line(StringBuilder out, Object... fields) {
        out.append(Arrays.stream(fields)
                        // Escape the separator so a note containing "|" can't shift fields around.
                        .map(f -> Objects.toString(f, "∅").replace("\\", "\\\\").replace("|", "\\|").replace("\n", "\\n"))
                        .collect(Collectors.joining("|")))
                .append('\n');
    }
}
