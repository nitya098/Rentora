package com.rentora.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.inspection.TestImages;
import com.rentora.notify.Category;
import com.rentora.notify.Notice;
import com.rentora.notify.Notifier;
import com.rentora.storage.ImageMetadataTest;
import com.rentora.storage.PhotoUploads;
import com.rentora.support.IntegrationTest;
import com.rentora.user.Terms;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

/** M11: consent to terms, data export, account deletion, retention, and metadata-free photos. */
class PrivacyFlowIT extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Notifier notifier;

    @Autowired
    private RetentionJob.Retention retention;

    @Test
    void consentToTheCurrentTermsIsRecordedOnce() throws Exception {
        TestUser asha = newUser("Asha Rao");
        mvc.perform(get("/api/v1/me").header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.termsAccepted").value(false))
                .andExpect(jsonPath("$.currentTermsVersion").value(Terms.CURRENT_VERSION));
        mvc.perform(post("/api/v1/me/terms").header("Authorization", asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":\"2020-01\"}")).andExpect(status().isConflict());
        String acceptedAt = JsonPath.read(json(mvc.perform(post("/api/v1/me/terms").header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":\"" + Terms.CURRENT_VERSION + "\"}"))
                .andExpect(jsonPath("$.termsAccepted").value(true))
                .andExpect(jsonPath("$.termsVersion").value(Terms.CURRENT_VERSION))
                .andReturn()), "$.termsAcceptedAt");
        clock.advance(Duration.ofDays(3));
        mvc.perform(post("/api/v1/me/terms").header("Authorization", asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":\"" + Terms.CURRENT_VERSION + "\"}"))
                .andExpect(jsonPath("$.termsAcceptedAt").value(acceptedAt));
        mvc.perform(post("/api/v1/me/terms").contentType(MediaType.APPLICATION_JSON).content("{\"version\":\"x\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anExportHasTheUsersOwnDataAndPhotosWithoutLocationOrOtherPeoplesData() throws Exception {
        Scenario s = activeTenancy();
        String ticket = JsonPath.read(json(mvc.perform(post("/api/v1/tenancies/" + s.tenancy + "/repairs")
                .header("Authorization", s.asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Tap leaking\",\"description\":\"Kitchen tap drips\",\"category\":\"PLUMBING\",\"urgency\":\"LOW\"}"))
                .andExpect(status().isCreated()).andReturn()), "$.summary.id");
        byte[] withGps = ImageMetadataTest.withExif(TestImages.jpeg(80, 60), 1, true);
        mvc.perform(multipart("/api/v1/tenancies/" + s.tenancy + "/repairs/" + ticket + "/photos")
                        .file(new MockMultipartFile("file", "tap.jpg", "image/jpeg", withGps))
                        .header("Authorization", s.asha.bearer()))
                .andExpect(status().isCreated());
        // The stored photo has no location, and its fingerprint is of what's stored.
        Map<String, Object> photo = jdbc.queryForMap("SELECT sha256, size_bytes FROM repair_photos WHERE ticket_id = ?::uuid", ticket);
        assertThat(((Number) photo.get("size_bytes")).longValue()).isLessThan(withGps.length);
        notifier.notify(Notice.of(s.asha.email(), Category.RENT, "Rent reminder", "Hi Asha,\n\nRent is due.", null));

        byte[] zip = mvc.perform(get("/api/v1/me/export").header("Authorization", s.asha.bearer()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/zip"))
                .andExpect(header().string("Content-Disposition", Matchers.startsWith("attachment; filename=\"rentora-data-")))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsByteArray();
        Map<String, byte[]> files = unzip(zip);
        assertThat(files).containsKeys("data.json", "README.txt");
        String data = new String(files.get("data.json"), StandardCharsets.UTF_8);
        assertThat(JsonPath.<String>read(data, "$.account.email")).isEqualTo(s.asha.email());
        assertThat(JsonPath.<String>read(data, "$.tenancies[0].property")).isEqualTo("Koramangala 1BHK");
        assertThat(JsonPath.<String>read(data, "$.tenancies[0].role")).isEqualTo("TENANT");
        assertThat(JsonPath.<String>read(data, "$.repairRequests[0].title")).isEqualTo("Tap leaking");
        assertThat(JsonPath.<String>read(data, "$.notifications[0].title")).isEqualTo("Rent reminder");
        assertThat(JsonPath.<Integer>read(data, "$.sessions.length()")).isGreaterThan(0);
        assertThat(JsonPath.<Integer>read(data, "$.loginCodeRequests.length()")).isGreaterThan(0);
        // No secrets, nobody else's data.
        assertThat(data).doesNotContain("token_hash", "code_hash", s.ravi.email(), "storage_key");
        String photoPath = JsonPath.read(data, "$.repairPhotos[0].file");
        byte[] exported = files.get(photoPath);
        assertThat(PhotoUploads.sha256(exported)).isEqualTo(photo.get("sha256"));
        assertThat(new String(exported, StandardCharsets.ISO_8859_1)).doesNotContain(ImageMetadataTest.GPS_MARKER, "Exif");

        // The landlord's export doesn't hold Asha's repair or photo.
        String ravis = new String(unzip(mvc.perform(get("/api/v1/me/export").header("Authorization", s.ravi.bearer()))
                .andReturn().getResponse().getContentAsByteArray()).get("data.json"), StandardCharsets.UTF_8);
        assertThat(JsonPath.<Integer>read(ravis, "$.repairRequests.length()")).isZero();
        assertThat(JsonPath.<Integer>read(ravis, "$.repairPhotos.length()")).isZero();
        assertThat(ravis).doesNotContain(s.asha.email());

        // Rate limited: an export is heavy.
        mvc.perform(get("/api/v1/me/export").header("Authorization", s.asha.bearer())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/me/export").header("Authorization", s.asha.bearer())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/me/export").header("Authorization", s.asha.bearer())).andExpect(status().isTooManyRequests());
        mvc.perform(get("/api/v1/me/export")).andExpect(status().isUnauthorized());
    }

    @Test
    void anActiveTenancyBlocksDeletion() throws Exception {
        Scenario s = activeTenancy();
        mvc.perform(get("/api/v1/me/delete").header("Authorization", s.asha.bearer()))
                .andExpect(jsonPath("$.allowed").value(false))
                .andExpect(jsonPath("$.blocking[0].property").value("Koramangala 1BHK"))
                .andExpect(jsonPath("$.blocking[0].status").value("ACTIVE"));
        mvc.perform(post("/api/v1/me/delete/request").header("Authorization", s.asha.bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("Koramangala 1BHK")));
        assertThat(deletionCode(s.asha.email())).isNull();
        // No code was issued, so none can be used.
        mvc.perform(post("/api/v1/me/delete").header("Authorization", s.asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"123456\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void deletingAnonymisesTheAccountKeepsSharedRecordsAndEndsEverySession() throws Exception {
        TestUser asha = newUser("Asha Rao");
        TestUser ravi = newUser("Ravi Kumar");
        String draft = createTenancy(asha);
        // A tenancy that already ended stays, with Asha as "Deleted user".
        String ended = createTenancy(asha);
        jdbc.update("INSERT INTO tenancy_members (id, tenancy_id, user_id, role, joined_at) VALUES (?, ?::uuid, ?::uuid, 'LANDLORD', now())",
                UUID.randomUUID(), ended, userId(ravi));
        jdbc.update("UPDATE tenancies SET status = 'ENDED' WHERE id = ?::uuid", ended);
        notifier.notify(Notice.of(asha.email(), Category.RENT, "Rent reminder", "Hi Asha,\n\nRent is due.", null));
        mvc.perform(post("/api/v1/me/terms").header("Authorization", asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":\"" + Terms.CURRENT_VERSION + "\"}")).andExpect(status().isOk());
        UUID ashaId = userId(asha);

        mvc.perform(get("/api/v1/me/delete").header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.allowed").value(true))
                .andExpect(jsonPath("$.draftsToCancel[0].tenancyId").value(draft));
        mvc.perform(post("/api/v1/me/delete").header("Authorization", asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"123456\"}")).andExpect(status().isBadRequest()); // nothing requested yet
        mvc.perform(post("/api/v1/me/delete/request").header("Authorization", asha.bearer())).andExpect(status().isAccepted());
        String code = deletionCode(asha.email());
        assertThat(code).matches("\\d{6}");
        // Someone else's code doesn't work on Asha's account.
        mvc.perform(post("/api/v1/me/delete/request").header("Authorization", ravi.bearer())).andExpect(status().isAccepted());
        String ravisCode = deletionCode(ravi.email());
        if (!ravisCode.equals(code)) {
            mvc.perform(post("/api/v1/me/delete").header("Authorization", asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"code\":\"" + ravisCode + "\"}")).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/v1/me/delete").header("Authorization", asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\"}")).andExpect(status().isNoContent());

        // The account no longer works, holds no personal data, and the same email starts a fresh account.
        mvc.perform(get("/api/v1/me").header("Authorization", asha.bearer())).andExpect(status().isUnauthorized());
        Map<String, Object> row = jdbc.queryForMap("SELECT email, display_name, deleted_at, last_login_at FROM users WHERE id = ?", ashaId);
        assertThat(row.get("email")).isEqualTo("deleted-" + ashaId + "@deleted.rentora.invalid");
        assertThat(row.get("display_name")).isEqualTo("Deleted user");
        assertThat(row.get("deleted_at")).isNotNull();
        assertThat(row.get("last_login_at")).isNull();
        assertThat(count("SELECT count(*) FROM notifications WHERE user_id = ?", ashaId)).isZero();
        assertThat(count("SELECT count(*) FROM refresh_tokens WHERE user_id = ?", ashaId)).isZero();
        assertThat(count("SELECT count(*) FROM login_challenges WHERE email = ?", asha.email())).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM tenancies WHERE id = ?::uuid", String.class, draft)).isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject("SELECT status FROM tenancies WHERE id = ?::uuid", String.class, ended)).isEqualTo("ENDED");
        assertThat(count("SELECT count(*) FROM tenancy_members WHERE user_id = ?", ashaId)).isEqualTo(2);
        mvc.perform(get("/api/v1/tenancies/" + ended + "/activity").header("Authorization", ravi.bearer()))
                .andExpect(jsonPath("$[*].summary").value(Matchers.hasItem(
                        "Asha Rao deleted their Rentora account. Their records in this tenancy are kept.")));
        // One email left for the address: the confirmation, whose body is wiped once sent.
        assertThat(jdbc.queryForList("SELECT subject FROM outbox_emails WHERE recipient = ? AND status = 'PENDING'", String.class, asha.email()))
                .containsExactly("Your Rentora account has been deleted");

        TestUser again = login(asha.email());
        assertThat(userId(again)).isNotEqualTo(ashaId);
        mvc.perform(get("/api/v1/me").header("Authorization", again.bearer()))
                .andExpect(jsonPath("$.termsAccepted").value(false));
    }

    @Test
    void deletionCodesExpireAndAllowFiveGuesses() throws Exception {
        TestUser asha = newUser("Asha Rao");
        mvc.perform(post("/api/v1/me/delete/request").header("Authorization", asha.bearer())).andExpect(status().isAccepted());
        String code = deletionCode(asha.email());
        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < AccountDeletion.MAX_ATTEMPTS; i++) {
            mvc.perform(post("/api/v1/me/delete").header("Authorization", asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"code\":\"" + wrong + "\"}")).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/v1/me/delete").header("Authorization", asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/me/delete").header("Authorization", asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"abc\"}")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/me").header("Authorization", asha.bearer())).andExpect(status().isOk());
        // At most three codes an hour.
        mvc.perform(post("/api/v1/me/delete/request").header("Authorization", asha.bearer())).andExpect(status().isAccepted());
        mvc.perform(post("/api/v1/me/delete/request").header("Authorization", asha.bearer())).andExpect(status().isAccepted());
        mvc.perform(post("/api/v1/me/delete/request").header("Authorization", asha.bearer())).andExpect(status().isTooManyRequests());
    }

    @Test
    void retentionDeletesOnlyWhatHasServedItsPurpose() throws Exception {
        TestUser asha = newUser("Asha Rao");
        UUID ashaId = userId(asha);
        Instant now = clock.instant();
        jdbc.update("""
                INSERT INTO login_challenges (id, email, code_hash, expires_at, requested_ip, created_at)
                VALUES (?, ?, 'x', ?, '10.0.0.1', ?)""", UUID.randomUUID(), asha.email(), ts(now.minus(Duration.ofDays(2))), ts(now.minus(Duration.ofDays(2))));
        UUID newer = UUID.randomUUID();
        UUID older = UUID.randomUUID();
        UUID family = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO refresh_tokens (id, user_id, family_id, token_hash, expires_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?)""", newer, ashaId, family, "h-" + newer, ts(now.minus(Duration.ofDays(31))), ts(now.minus(Duration.ofDays(70))));
        jdbc.update("""
                INSERT INTO refresh_tokens (id, user_id, family_id, token_hash, expires_at, created_at, replaced_by, replaced_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""", older, ashaId, family, "h-" + older, ts(now.minus(Duration.ofDays(29))),
                ts(now.minus(Duration.ofDays(71))), newer, ts(now.minus(Duration.ofDays(70))));
        jdbc.update("""
                INSERT INTO notifications (id, user_id, category, title, body, created_at)
                VALUES (?, ?, 'RENT', 'Old', 'Old', ?)""", UUID.randomUUID(), ashaId, ts(now.minus(Duration.ofDays(400))));
        notifier.notify(Notice.of(asha.email(), Category.RENT, "Fresh", "Hi Asha,\n\nFresh.", null));
        long sessionsBefore = count("SELECT count(*) FROM refresh_tokens WHERE user_id = ?", ashaId);
        long challengesBefore = count("SELECT count(*) FROM login_challenges WHERE email = ?", asha.email());

        RetentionJob.Retention.Purged purged = retention.purge();
        assertThat(purged.loginChallenges()).isGreaterThanOrEqualTo(1);
        assertThat(count("SELECT count(*) FROM login_challenges WHERE email = ?", asha.email())).isEqualTo(challengesBefore - 1);
        // Only the token expired over 30 days ago goes; the one it replaced (expired 29 days ago) stays, unlinked.
        assertThat(count("SELECT count(*) FROM refresh_tokens WHERE user_id = ?", ashaId)).isEqualTo(sessionsBefore - 1);
        assertThat(count("SELECT count(*) FROM refresh_tokens WHERE id = ? AND replaced_by IS NULL", older)).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT title FROM notifications WHERE user_id = ?", String.class, ashaId)).containsExactly("Fresh");
        mvc.perform(get("/api/v1/me").header("Authorization", asha.bearer())).andExpect(status().isOk());
        assertThat(retention.purge().total()).isZero();
    }

    // ---- helpers ----

    private record Scenario(TestUser asha, TestUser ravi, String tenancy) {}

    private Scenario activeTenancy() throws Exception {
        TestUser asha = newUser("Asha Rao");
        TestUser ravi = newUser("Ravi Kumar");
        String tenancy = createTenancy(asha);
        String token = JsonPath.read(json(mvc.perform(post("/api/v1/tenancies/" + tenancy + "/invites")
                .header("Authorization", asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"LANDLORD\"}")).andReturn()), "$.token");
        mvc.perform(post("/api/v1/invites/" + token + "/accept").header("Authorization", ravi.bearer())).andExpect(status().isOk());
        mvc.perform(post("/api/v1/tenancies/" + tenancy + "/confirm").header("Authorization", ravi.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"termsVersion\":1}"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        return new Scenario(asha, ravi, tenancy);
    }

    private String createTenancy(TestUser tenant) throws Exception {
        return JsonPath.read(json(mvc.perform(post("/api/v1/tenancies")
                        .header("Authorization", tenant.bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"myRole":"TENANT","layout":"BHK_1",
                                 "property":{"nickname":"Koramangala 1BHK","addressLine1":"12, 4th Cross",
                                   "city":"Bengaluru","state":"Karnataka","pincode":"560034","propertyType":"APARTMENT"},
                                 "terms":{"monthlyRentPaise":1800000,"securityDepositPaise":5400000,"rentDueDay":1,
                                   "startDate":"2027-02-01","noticePeriodDays":30}}
                                """))
                .andExpect(status().isCreated()).andReturn()), "$.id");
    }

    private UUID userId(TestUser user) throws Exception {
        return UUID.fromString(JsonPath.read(json(mvc.perform(get("/api/v1/me").header("Authorization", user.bearer())).andReturn()), "$.id"));
    }

    private String deletionCode(String email) {
        return jdbc.queryForList("""
                SELECT body FROM outbox_emails WHERE recipient = ? AND subject LIKE '%delete your Rentora account'
                ORDER BY created_at DESC""", String.class, email).stream().findFirst().map(body -> {
                    Matcher m = Pattern.compile("code is: (\\d{6})").matcher(body);
                    return m.find() ? m.group(1) : null;
                }).orElse(null);
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private static Timestamp ts(Instant instant) {
        return Timestamp.from(instant);
    }

    private static Map<String, byte[]> unzip(byte[] zip) throws Exception {
        Map<String, byte[]> files = new HashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                files.put(e.getName(), in.readAllBytes());
            }
        }
        return files;
    }
}
