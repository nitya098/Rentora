package com.rentora.privacy;

import com.rentora.common.ratelimit.RateLimiter;
import com.rentora.storage.PhotoStorage;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Everything Rentora holds about one user, as a ZIP they can keep (DPDP Act 2023, s.11: right to access a
 * summary of personal data). {@code data.json} has their account, the tenancies they belong to and the records
 * they made; {@code photos/} has the photos they uploaded, as stored.
 *
 * <p>Records other members made in a shared tenancy aren't included: they are those members' data, and each
 * member can see them in the app. Secrets (code and token hashes) are never exported.
 */
@Service
public class DataExport {

    private static final Logger log = LoggerFactory.getLogger(DataExport.class);

    static final int EXPORTS_PER_WINDOW = 3;
    static final Duration WINDOW = Duration.ofHours(1);

    private final JdbcClient jdbc;
    private final PhotoStorage storage;
    private final RateLimiter rateLimiter;
    private final Clock clock;
    private final JsonMapper json;

    public DataExport(JdbcClient jdbc, PhotoStorage storage, RateLimiter rateLimiter, Clock clock) {
        this.jdbc = jdbc;
        this.storage = storage;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
        this.json = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
    }

    /** A collected export, ready to be written as a ZIP. */
    public record Export(Map<String, Object> data, List<Photo> photos) {}

    public record Photo(String path, String storageKey) {}

    /** Counts towards the export rate limit; call once per download. */
    public void checkRateLimit(UUID userId) {
        rateLimiter.check("export:user:" + userId, EXPORTS_PER_WINDOW, WINDOW);
    }

    @Transactional(readOnly = true)
    public Export collect(UUID userId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exportedAt", clock.instant().toString());
        data.put("about", "Your personal data held by Rentora. Amounts are in paise (1 rupee = 100 paise). "
                + "Times are UTC. Photos you uploaded are in the photos folder.");
        data.put("account", one("""
                SELECT id, email, display_name, created_at, updated_at, last_login_at, terms_version,
                       terms_accepted_at, suspended_at, suspended_reason
                FROM users WHERE id = ?""", userId));
        data.put("tenancies", rows("""
                SELECT t.id AS tenancy_id, m.role, m.joined_at, m.confirmed_version, m.confirmed_at, t.status,
                       p.nickname AS property, p.address_line1, p.address_line2, p.locality, p.city, p.state, p.pincode,
                       t.monthly_rent_paise, t.security_deposit_paise, t.rent_due_day, t.start_date, t.end_date,
                       t.notice_period_days, t.activated_at, t.cancelled_at
                FROM tenancy_members m JOIN tenancies t ON t.id = m.tenancy_id JOIN properties p ON p.id = t.property_id
                WHERE m.user_id = ? ORDER BY m.joined_at""", userId));
        data.put("propertiesCreated", rows("""
                SELECT id, nickname, address_line1, address_line2, locality, city, state, pincode, property_type, created_at
                FROM properties WHERE created_by = ? ORDER BY created_at""", userId));
        data.put("payments", rows("""
                SELECT id, tenancy_id, amount_paise, method, status, paid_on, reference, note, gateway_order_id,
                       gateway_payment_id, failure_reason, created_at, settled_at, decided_at, decision_reason,
                       (payer_id = ?) AS you_paid, (recorded_by = ?) AS you_recorded
                FROM payments WHERE payer_id = ? OR recorded_by = ? ORDER BY created_at""", userId, userId, userId, userId));
        data.put("moveOutNotices", rows("""
                SELECT id, tenancy_id, given_at, move_out_date, note, withdrawn_at
                FROM tenancy_notices WHERE given_by = ? ORDER BY given_at""", userId));
        data.put("repairRequests", rows("""
                SELECT id, tenancy_id, number, title, description, category, urgency, room_name, status, raised_at,
                       acknowledged_at, resolved_at, closed_at, cost_paise, cost_borne_by
                FROM repair_tickets WHERE raised_by = ? ORDER BY raised_at""", userId));
        data.put("agreementsUploaded", rows("""
                SELECT id, tenancy_id, source, file_name, size_bytes, page_count, created_at
                FROM agreement_documents WHERE uploaded_by = ? ORDER BY created_at""", userId));
        data.put("agreementQuestions", rows("""
                SELECT q.id, d.tenancy_id, q.question, q.result, q.created_at
                FROM agreement_questions q JOIN agreement_documents d ON d.id = q.document_id
                WHERE q.asked_by = ? ORDER BY q.created_at""", userId));
        data.put("documentsIssuedToYou", rows("""
                SELECT code, kind, tenancy_id, title, sha256, size_bytes, pages, issued_at
                FROM issued_documents WHERE issued_to = ? ORDER BY issued_at""", userId));
        data.put("activityByYou", rows("""
                SELECT tenancy_id, action, summary, created_at
                FROM audit_events WHERE actor_id = ? ORDER BY created_at""", userId));
        data.put("notifications", rows("""
                SELECT id, tenancy_id, category, title, body, link, created_at, read_at
                FROM notifications WHERE user_id = ? ORDER BY created_at""", userId));
        data.put("emailPreferences", rows("""
                SELECT category, email_enabled FROM notification_preferences WHERE user_id = ? ORDER BY category""", userId));
        data.put("sessions", rows("""
                SELECT created_at, expires_at, revoked_at, user_agent, ip
                FROM refresh_tokens WHERE user_id = ? ORDER BY created_at""", userId));
        data.put("loginCodeRequests", rows("""
                SELECT c.created_at, c.requested_ip
                FROM login_challenges c JOIN users u ON u.email = c.email
                WHERE u.id = ? ORDER BY c.created_at""", userId));

        List<Map<String, Object>> inspectionPhotos = rows("""
                SELECT ph.id, i.tenancy_id, i.type AS inspection, ii.room_name AS room, ii.name AS item, ph.content_type, ph.size_bytes,
                       ph.sha256, ph.width, ph.height, ph.received_at, ph.storage_key
                FROM inspection_photos ph JOIN inspection_items ii ON ii.id = ph.inspection_item_id
                JOIN inspections i ON i.id = ii.inspection_id
                WHERE ph.uploaded_by = ? ORDER BY ph.received_at""", userId);
        List<Map<String, Object>> repairPhotos = rows("""
                SELECT ph.id, t.tenancy_id, t.number AS repair_number, ph.content_type, ph.size_bytes, ph.sha256,
                       ph.width, ph.height, ph.received_at, ph.storage_key
                FROM repair_photos ph JOIN repair_tickets t ON t.id = ph.ticket_id
                WHERE ph.uploaded_by = ? ORDER BY ph.received_at""", userId);
        List<Photo> photos = new ArrayList<>();
        photos.addAll(filesFor(inspectionPhotos, "photos/inspections/"));
        photos.addAll(filesFor(repairPhotos, "photos/repairs/"));
        data.put("inspectionPhotos", inspectionPhotos);
        data.put("repairPhotos", repairPhotos);
        return new Export(data, photos);
    }

    /** Writes the export as a ZIP. A photo that can't be read is listed in {@code missing-photos.txt}. */
    public void write(Export export, OutputStream out) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            zip.putNextEntry(new ZipEntry("data.json"));
            zip.write(json.writeValueAsBytes(export.data()));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("README.txt"));
            zip.write(README.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            StringBuilder missing = new StringBuilder();
            for (Photo photo : export.photos()) {
                try (InputStream in = storage.open(photo.storageKey())) {
                    zip.putNextEntry(new ZipEntry(photo.path()));
                    in.transferTo(zip);
                    zip.closeEntry();
                } catch (RuntimeException | IOException e) {
                    log.warn("Export: could not read photo {}", photo.storageKey(), e);
                    missing.append(photo.path()).append('\n');
                }
            }
            if (!missing.isEmpty()) {
                zip.putNextEntry(new ZipEntry("missing-photos.txt"));
                zip.write(("These photos couldn't be read when the export was made. Try again later.\n\n" + missing)
                        .getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
    }

    private static List<Photo> filesFor(List<Map<String, Object>> rows, String folder) {
        List<Photo> files = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String key = (String) row.remove("storage_key");
            String name = key.substring(key.lastIndexOf('/') + 1);
            String path = folder + name;
            row.put("file", path);
            files.add(new Photo(path, key));
        }
        return files;
    }

    private Map<String, Object> one(String sql, Object... params) {
        List<Map<String, Object>> found = rows(sql, params);
        return found.isEmpty() ? Map.of() : found.getFirst();
    }

    private List<Map<String, Object>> rows(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query((rs, n) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            var meta = rs.getMetaData();
            for (int c = 1; c <= meta.getColumnCount(); c++) {
                row.put(meta.getColumnLabel(c), plain(rs.getObject(c)));
            }
            return row;
        }).list();
    }

    /** JDBC types as plain JSON values: ISO-8601 times, dates and UUIDs as strings. */
    private static Object plain(Object value) {
        return switch (value) {
            case null -> null;
            case Timestamp t -> t.toInstant().toString();
            case Date d -> d.toLocalDate().toString();
            case OffsetDateTime o -> o.toInstant().toString();
            case Instant i -> i.toString();
            case UUID u -> u.toString();
            default -> value;
        };
    }

    private static final String README = """
            Your Rentora data
            =================

            data.json   Your account, the tenancies you belong to, and everything you recorded in Rentora:
                        payments, repair requests, move-out notices, agreement questions, notifications,
                        email preferences, sessions (with the device and IP address that started them) and
                        login code requests.
            photos/     The photos you uploaded, exactly as Rentora stored them. Their SHA-256 fingerprints
                        in data.json match the ones in inspection reports.

            Records that other members of a tenancy made (their photos, their payments) are their data and
            are not included. You can see them in the app while you are a member.

            Questions about your data: see the privacy notice at /privacy on the Rentora website.
            """;
}
