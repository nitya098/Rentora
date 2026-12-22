package com.rentora.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.storage.PhotoStorage;
import com.rentora.support.IntegrationTest;
import java.time.Duration;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** M4 acceptance: review, dispute, sign, lock, deadline, amendments, integrity check and PDF report. */
class SignoffFlowIT extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PhotoStorage storage;

    @Test
    void reviewerDisputesAcceptsAndSigningLocksTheRecord() throws Exception {
        Scenario s = activeTenancyWithCompletedInspection();
        verify(inspectionMailer).reviewRequested(eq(s.ravi.email()), eq("Ravi Kumar"), eq("Asha Rao"), anyString(), any(), anyString(),
                eq(com.rentora.inspection.InspectionType.MOVE_IN));

        detail(s.asha, s).andExpect(jsonPath("$.summary.status").value("COMPLETED"))
                .andExpect(jsonPath("$.summary.reviewDeadline").exists())
                .andExpect(jsonPath("$.review.iAmReviewer").value(false))
                .andExpect(jsonPath("$.review.iHaveSigned").value(true))
                .andExpect(jsonPath("$.review.awaitingSignatureFrom[0]").value("Ravi Kumar"))
                .andExpect(jsonPath("$.review.canFinalize").value(false));
        detail(s.ravi, s).andExpect(jsonPath("$.review.iAmReviewer").value(true))
                .andExpect(jsonPath("$.review.itemsAwaitingMyReview").value(38));

        // The completer has signed by completing; they don't review their own record.
        review(s.asha, s, s.items.get(0), "ACCEPTED", null).andExpect(status().isConflict());

        sign(s.ravi, s).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("38 items still need your accept or dispute."));
        review(s.ravi, s, s.items.get(5), "DISPUTED", null).andExpect(status().isBadRequest());
        review(s.ravi, s, s.items.get(5), "DISPUTED", "The fan already wobbled before move-in? No: it was fine.")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review.disputedItems").value(1));
        upload(s.ravi, s, s.items.get(5), TestImages.jpeg(30, 20))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.purpose").value("DISPUTE"));
        post(s.ravi, s, "/review/accept-remaining").andExpect(jsonPath("$.review.itemsAwaitingMyReview").value(0));

        sign(s.ravi, s).andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status").value("LOCKED"))
                .andExpect(jsonPath("$.summary.recordHash").value(org.hamcrest.Matchers.matchesPattern("[0-9a-f]{64}")))
                .andExpect(jsonPath("$.signoffs.length()").value(2))
                .andExpect(jsonPath("$.signoffs[1].outcome").value("SIGNED"));
        verify(inspectionMailer, times(2)).locked(anyString(), anyString(), anyString(), anyString(), any());

        // Locked: nothing can change through the API...
        mvc.perform(patch(base(s) + "/items/" + s.items.get(0))
                        .header("Authorization", s.asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"condition\":\"DAMAGED\",\"note\":\"x\"}"))
                .andExpect(status().isConflict());
        post(s.asha, s, "/reopen").andExpect(status().isConflict());
        upload(s.asha, s, s.items.get(0), TestImages.jpeg(10, 10)).andExpect(status().isConflict());

        // ...or directly in the database.
        assertThatThrownBy(() -> jdbc.update("update inspection_items set note = 'tampered' where id = ?::uuid", s.items.get(0)))
                .hasMessageContaining("is locked");
        assertThatThrownBy(() -> jdbc.update("delete from inspection_item_reviews"))
                .hasMessageContaining("is locked");
        assertThatThrownBy(() -> jdbc.update("update inspections set record_hash = 'x' where id = ?::uuid", s.inspection))
                .hasMessageContaining("is locked");

        List<String> actions = JsonPath.read(json(mvc.perform(get("/api/v1/tenancies/" + s.tenancy + "/activity")
                .header("Authorization", s.asha.bearer())).andReturn()), "$[*].action");
        assertThat(actions).contains("INSPECTION_SIGNED", "INSPECTION_LOCKED");
    }

    @Test
    void afterTheDeadlineAnyMemberCanLockAndSilenceIsRecordedAsNoResponse() throws Exception {
        Scenario s = activeTenancyWithCompletedInspection();

        post(s.asha, s, "/finalize").andExpect(status().isConflict());
        clock.advance(Duration.ofDays(8));
        detail(s.asha, s).andExpect(jsonPath("$.review.canFinalize").value(true));

        post(s.asha, s, "/finalize").andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status").value("LOCKED"))
                .andExpect(jsonPath("$.signoffs[?(@.name == 'Ravi Kumar')].outcome").value(org.hamcrest.Matchers.hasItem("NO_RESPONSE")));
        sign(s.ravi, s).andExpect(status().isConflict());
    }

    @Test
    void reopeningDuringReviewClearsReviewsAndSignatures() throws Exception {
        Scenario s = activeTenancyWithCompletedInspection();
        review(s.ravi, s, s.items.get(0), "DISPUTED", "Not true").andExpect(status().isOk());

        post(s.asha, s, "/reopen").andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.signoffs.length()").value(0))
                .andExpect(jsonPath("$.review.disputedItems").value(0));
    }

    @Test
    void lockedRecordsPassTheIntegrityCheckAndTamperingIsDetected() throws Exception {
        Scenario s = activeTenancyWithCompletedInspection(true);
        post(s.ravi, s, "/review/accept-remaining");
        sign(s.ravi, s).andExpect(jsonPath("$.summary.status").value("LOCKED"));

        mvc.perform(get(base(s) + "/verify").header("Authorization", s.ravi.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intact").value(true))
                .andExpect(jsonPath("$.recordMatches").value(true))
                .andExpect(jsonPath("$.photosChecked").value(1));

        // Someone with access to the storage bucket swaps the photo file.
        String key = jdbc.queryForObject("select storage_key from inspection_photos p join inspection_items i "
                + "on i.id = p.inspection_item_id where i.inspection_id = ?::uuid", String.class, s.inspection);
        storage.delete(key);
        storage.put(key, TestImages.jpeg(31, 31), "image/jpeg");

        mvc.perform(get(base(s) + "/verify").header("Authorization", s.asha.bearer()))
                .andExpect(jsonPath("$.intact").value(false))
                .andExpect(jsonPath("$.recordMatches").value(true))
                .andExpect(jsonPath("$.photosMismatched").value(1));
    }

    @Test
    void amendmentsAreOnlyForLockedRecordsAndCannotBeEdited() throws Exception {
        Scenario s = activeTenancyWithCompletedInspection();
        amend(s.asha, s, null, "Too early").andExpect(status().isConflict());

        post(s.ravi, s, "/review/accept-remaining");
        sign(s.ravi, s);
        amend(s.asha, s, s.items.get(2), "The landlord replaced the tap washer on 3 Feb.")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amendments[0].authorName").value("Asha Rao"))
                .andExpect(jsonPath("$.amendments[0].itemName").exists());

        assertThatThrownBy(() -> jdbc.update("update inspection_amendments set text = 'changed'"))
                .hasMessageContaining("append-only");
    }

    @Test
    void reportPdfIsADraftUntilLockedThenCarriesTheFingerprint() throws Exception {
        Scenario s = activeTenancyWithCompletedInspection(true);
        review(s.ravi, s, s.items.get(1), "DISPUTED", "The meter reading was 4821, not 4812.");

        String draft = pdfText(s.asha, s);
        assertThat(draft).contains("Koramangala 1BHK", "DRAFT", "Awaiting signature", "Disputed by Ravi Kumar",
                "₹54,000", "SHA-256");

        post(s.ravi, s, "/review/accept-remaining");
        MvcResult signed = sign(s.ravi, s).andReturn();
        String hash = JsonPath.read(json(signed), "$.summary.recordHash");

        String locked = pdfText(s.ravi, s);
        assertThat(locked).contains("Locked on", hash, "Record fingerprint").doesNotContain("DRAFT");
        assertThat(locked).containsPattern("Signed \\d+ \\w+ \\d{4}");
    }

    @Test
    void outsidersCannotReviewSignOrDownload() throws Exception {
        Scenario s = activeTenancyWithCompletedInspection();
        TestUser mallory = newUser("Mallory");
        review(mallory, s, s.items.get(0), "ACCEPTED", null).andExpect(status().isNotFound());
        sign(mallory, s).andExpect(status().isNotFound());
        mvc.perform(get(base(s) + "/report.pdf").header("Authorization", mallory.bearer())).andExpect(status().isNotFound());
        mvc.perform(get(base(s) + "/verify").header("Authorization", mallory.bearer())).andExpect(status().isNotFound());
    }

    // ---- scenario ----

    record Scenario(TestUser asha, TestUser ravi, String tenancy, String inspection, List<String> items) {}

    private Scenario activeTenancyWithCompletedInspection() throws Exception {
        return activeTenancyWithCompletedInspection(false);
    }

    /** Asha (tenant) and Ravi (landlord) with an active tenancy; Asha records and completes the inspection. */
    private Scenario activeTenancyWithCompletedInspection(boolean withPhoto) throws Exception {
        TestUser asha = newUser("Asha Rao");
        TestUser ravi = newUser("Ravi Kumar");
        MvcResult created = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/tenancies")
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"myRole":"TENANT","layout":"BHK_1",
                                 "property":{"nickname":"Koramangala 1BHK","addressLine1":"12, 4th Cross",
                                   "city":"Bengaluru","state":"Karnataka","pincode":"560034","propertyType":"APARTMENT"},
                                 "terms":{"monthlyRentPaise":1800000,"securityDepositPaise":5400000,"rentDueDay":1,
                                   "startDate":"2027-02-01","noticePeriodDays":30}}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String tenancy = JsonPath.read(json(created), "$.id");
        MvcResult invite = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                "/api/v1/tenancies/" + tenancy + "/invites")
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"LANDLORD\"}"))
                .andReturn();
        String token = JsonPath.read(json(invite), "$.token");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/invites/" + token + "/accept")
                .header("Authorization", ravi.bearer())).andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/tenancies/" + tenancy + "/confirm")
                        .header("Authorization", ravi.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"termsVersion\":1}"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        MvcResult started = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                "/api/v1/tenancies/" + tenancy + "/inspections")
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"MOVE_IN\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String inspection = JsonPath.read(json(started), "$.summary.id");
        List<String> items = JsonPath.read(json(started), "$.rooms[*].items[*].id");
        Scenario s = new Scenario(asha, ravi, tenancy, inspection, items);
        for (int i = 0; i < items.size(); i++) {
            String body = i == 1
                    ? "{\"condition\":\"WORN\",\"note\":\"Meter reads 4812 units\"}"
                    : "{\"condition\":\"GOOD\"}";
            mvc.perform(patch(base(s) + "/items/" + items.get(i))
                            .header("Authorization", asha.bearer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk());
        }
        if (withPhoto) {
            upload(asha, s, items.get(1), TestImages.jpeg(64, 48)).andExpect(status().isCreated());
        }
        post(asha, s, "/complete").andExpect(status().isOk());
        return s;
    }

    // ---- helpers ----

    private static String base(Scenario s) {
        return "/api/v1/tenancies/" + s.tenancy + "/inspections/" + s.inspection;
    }

    private ResultActions detail(TestUser user, Scenario s) throws Exception {
        return mvc.perform(get(base(s)).header("Authorization", user.bearer()));
    }

    private ResultActions post(TestUser user, Scenario s, String path) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(base(s) + path)
                .header("Authorization", user.bearer()));
    }

    private ResultActions sign(TestUser user, Scenario s) throws Exception {
        return post(user, s, "/sign");
    }

    private ResultActions review(TestUser user, Scenario s, String item, String decision, String comment) throws Exception {
        String body = comment == null
                ? "{\"decision\":\"" + decision + "\"}"
                : "{\"decision\":\"" + decision + "\",\"comment\":\"" + comment + "\"}";
        return mvc.perform(put(base(s) + "/items/" + item + "/review")
                .header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions amend(TestUser user, Scenario s, String item, String text) throws Exception {
        String body = item == null
                ? "{\"text\":\"" + text + "\"}"
                : "{\"itemId\":\"" + item + "\",\"text\":\"" + text + "\"}";
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(base(s) + "/amendments")
                .header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions upload(TestUser user, Scenario s, String item, byte[] bytes) throws Exception {
        return mvc.perform(multipart(base(s) + "/items/" + item + "/photos")
                .file(new MockMultipartFile("file", "photo.jpg", "image/jpeg", bytes))
                .header("Authorization", user.bearer()));
    }

    private String pdfText(TestUser user, Scenario s) throws Exception {
        MvcResult result = mvc.perform(get(base(s) + "/report.pdf").header("Authorization", user.bearer()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")))
                .andReturn();
        byte[] bytes = result.getResponse().getContentAsByteArray();
        assertThat(new String(bytes, 0, 5)).isEqualTo("%PDF-");
        try (PDDocument document = Loader.loadPDF(bytes)) {
            return new PDFTextStripper().getText(document).replace("\r", "");
        }
    }
}
