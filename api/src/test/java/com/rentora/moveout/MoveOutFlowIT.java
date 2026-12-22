package com.rentora.moveout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.inspection.InspectionType;
import com.rentora.support.IntegrationTest;
import java.time.Instant;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** M6 acceptance: notice to vacate, rent adjusted to the move-out date, and a move-out inspection compared with move-in. */
class MoveOutFlowIT extends IntegrationTest {

    /** 20 March 2027, noon in India. */
    private static final Instant MAR_20 = Instant.parse("2027-03-20T06:30:00Z");

    @Test
    void noticeEndsRentEarlyAndWithdrawingRestoresIt() throws Exception {
        Scenario s = activeTenancy();
        clock.setTo(MAR_20);
        rent(s.asha, s).andExpect(jsonPath("$.charges[0].label").value("Rent · Apr 2027"))
                .andExpect(jsonPath("$.endsOn").doesNotExist());

        overview(s.ravi, s).andExpect(jsonPath("$.canGiveNotice").value(true))
                .andExpect(jsonPath("$.earliestMoveOutDate").value("2027-04-19"))
                .andExpect(jsonPath("$.canStartInspection").value(false))
                .andExpect(jsonPath("$.inspectionBlockedReason").value(containsString("move-in record")));
        notice(s.asha, s, "2027-04-10").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("With 30 days' notice, the earliest move-out date is 19 Apr 2027."));
        notice(s.asha, s, "2027-04-19").andExpect(status().isCreated())
                .andExpect(jsonPath("$.notice.givenByName").value("Asha Rao"))
                .andExpect(jsonPath("$.notice.canWithdraw").value(true))
                .andExpect(jsonPath("$.lastDay").value("2027-04-19"))
                .andExpect(jsonPath("$.canGiveNotice").value(false));
        verify(moveOutMailer).noticeGiven(eq(s.ravi.email()), eq("Ravi Kumar"), eq("Asha Rao"), anyString(), eq("19 Apr 2027"),
                contains("/move-out"));
        notice(s.ravi, s, "2027-05-01").andExpect(status().isConflict());

        // April was charged in full on 20 Mar (due 1 Apr); it's now 19 of 30 days: 18,000 × 19 ÷ 30 = 11,400.
        rent(s.asha, s).andExpect(jsonPath("$.endsOn").value("2027-04-19"))
                .andExpect(jsonPath("$.charges[0].label").value("Rent · Apr 2027 (19 days)"))
                .andExpect(jsonPath("$.charges[0].amountPaise").value(1_140_000))
                .andExpect(jsonPath("$.statement[?(@.kind == 'RENT_ADJUSTMENT')].paidPaise").value(hasItem(660_000)))
                .andExpect(jsonPath("$.ledger.balanced").value(true))
                .andExpect(jsonPath("$.ledger.balances.RENT_INCOME").value(-(1_800_000 * 2 + 1_140_000)));
        // Loading again changes nothing.
        rent(s.asha, s).andExpect(jsonPath("$.statement.length()").value(5));

        mvc.perform(post(base(s) + "/notice/withdraw").header("Authorization", s.ravi.bearer())).andExpect(status().isConflict());
        mvc.perform(post(base(s) + "/notice/withdraw").header("Authorization", s.asha.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.notice").doesNotExist())
                .andExpect(jsonPath("$.canGiveNotice").value(true));
        verify(moveOutMailer).noticeWithdrawn(eq(s.ravi.email()), any(), eq("Asha Rao"), any(), any());
        rent(s.asha, s).andExpect(jsonPath("$.charges[0].label").value("Rent · Apr 2027"))
                .andExpect(jsonPath("$.charges[0].amountPaise").value(1_800_000))
                .andExpect(jsonPath("$.statement.length()").value(6))
                .andExpect(jsonPath("$.ledger.balances.RENT_INCOME").value(-1_800_000 * 3));
    }

    @Test
    void moveOutIsComparedItemByItemWithTheLockedMoveIn() throws Exception {
        Scenario s = activeTenancy();
        clock.setTo(Instant.parse("2027-02-01T06:30:00Z"));
        String moveIn = lockedMoveIn(s);

        clock.setTo(Instant.parse("2027-06-01T06:30:00Z"));
        startMoveOut(s.asha, s).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(containsString("Give notice first")));
        notice(s.ravi, s, "2027-07-01").andExpect(status().isCreated());
        startMoveOut(s.asha, s).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("opens on 17 Jun 2027")));

        clock.setTo(Instant.parse("2027-06-20T06:30:00Z"));
        overview(s.asha, s).andExpect(jsonPath("$.canStartInspection").value(true));
        MvcResult started = startMoveOut(s.asha, s).andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary.type").value("MOVE_OUT"))
                .andExpect(jsonPath("$.rooms[0].items[0].baseline.condition").value("GOOD"))
                .andExpect(jsonPath("$.rooms[0].items[0].baseline.change").value("PENDING"))
                .andReturn();
        String moveOut = JsonPath.read(json(started), "$.summary.id");
        List<String> items = JsonPath.read(json(started), "$.rooms[*].items[*].id");
        int moveInItems = JsonPath.read(json(mvc.perform(get(inspection(s, moveIn)).header("Authorization", s.asha.bearer()))
                .andReturn()), "$.summary.totalItems");
        assertThat(items).hasSize(moveInItems);
        startMoveOut(s.ravi, s).andExpect(status().isConflict());
        mvc.perform(post(base(s) + "/notice/withdraw").header("Authorization", s.ravi.bearer())).andExpect(status().isConflict());

        // Item 0 is now damaged (worse), item 1 was worn at move-in and is fine now (better), item 2 no longer applies.
        for (int i = 0; i < items.size(); i++) {
            String body = switch (i) {
                case 0 -> "{\"condition\":\"DAMAGED\",\"note\":\"Crack across the top\"}";
                case 2 -> "{\"condition\":\"NOT_APPLICABLE\"}";
                default -> "{\"condition\":\"GOOD\"}";
            };
            mvc.perform(patch(inspection(s, moveOut) + "/items/" + items.get(i)).header("Authorization", s.asha.bearer())
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        }
        String firstRoom = JsonPath.read(json(started), "$.rooms[0].name");
        mvc.perform(post(inspection(s, moveOut) + "/items").header("Authorization", s.asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomName\":\"" + firstRoom + "\",\"name\":\"Wall shelf\",\"category\":\"FURNITURE\"}"))
                .andExpect(status().isCreated());
        MvcResult detail = mvc.perform(get(inspection(s, moveOut)).header("Authorization", s.asha.bearer()))
                .andExpect(jsonPath("$.comparison.worse").value(1))
                .andExpect(jsonPath("$.comparison.better").value(1))
                .andExpect(jsonPath("$.comparison.changed").value(1))
                .andExpect(jsonPath("$.comparison.added").value(1))
                .andExpect(jsonPath("$.comparison.pending").value(0)) // the new item counts as added, not pending
                .andExpect(jsonPath("$.rooms[0].items[0].baseline.change").value("WORSE"))
                .andReturn();
        String added = JsonPath.<List<String>>read(json(detail), "$.rooms[*].items[?(@.name == 'Wall shelf')].id").get(0);
        mvc.perform(patch(inspection(s, moveOut) + "/items/" + added).header("Authorization", s.asha.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"condition\":\"GOOD\"}")).andExpect(status().isOk());

        mvc.perform(post(inspection(s, moveOut) + "/complete").header("Authorization", s.asha.bearer())).andExpect(status().isOk());
        verify(inspectionMailer).reviewRequested(eq(s.ravi.email()), any(), any(), any(), any(), contains("/move-out"),
                eq(InspectionType.MOVE_OUT));
        mvc.perform(post(inspection(s, moveOut) + "/review/accept-remaining").header("Authorization", s.ravi.bearer()))
                .andExpect(status().isOk());
        mvc.perform(post(inspection(s, moveOut) + "/sign").header("Authorization", s.ravi.bearer()))
                .andExpect(jsonPath("$.summary.status").value("LOCKED"));
        mvc.perform(get(inspection(s, moveOut) + "/verify").header("Authorization", s.asha.bearer()))
                .andExpect(jsonPath("$.intact").value(true));
        // The move-in record it was compared against is untouched.
        mvc.perform(get(inspection(s, moveIn) + "/verify").header("Authorization", s.asha.bearer()))
                .andExpect(jsonPath("$.intact").value(true));

        byte[] pdf = mvc.perform(get(inspection(s, moveOut) + "/report.pdf").header("Authorization", s.ravi.bearer()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        String text;
        try (PDDocument document = Loader.loadPDF(pdf)) {
            text = new PDFTextStripper().getText(document);
        }
        assertThat(text).contains("MOVE-OUT INSPECTION REPORT", "Changes since move-in", "Good  →  Damaged",
                "At move-in: Good", "(worse now)", "Not on the move-in record (added at move-out)");
        assertThat(text).doesNotContain("DRAFT");

        List<String> actions = JsonPath.read(json(mvc.perform(get(base(s) + "/activity").header("Authorization", s.asha.bearer()))
                .andReturn()), "$[*].summary");
        assertThat(actions).anyMatch(a -> a.contains("started the move-out inspection"));
    }

    // ---- helpers ----

    private record Scenario(TestUser asha, TestUser ravi, String tenancy) {}

    private Scenario activeTenancy() throws Exception {
        TestUser asha = newUser("Asha Rao");
        TestUser ravi = newUser("Ravi Kumar");
        String tenancy = JsonPath.read(json(mvc.perform(post("/api/v1/tenancies")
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
                .andReturn()), "$.id");
        String token = JsonPath.read(json(mvc.perform(post("/api/v1/tenancies/" + tenancy + "/invites")
                .header("Authorization", asha.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"LANDLORD\"}")).andReturn()), "$.token");
        mvc.perform(post("/api/v1/invites/" + token + "/accept").header("Authorization", ravi.bearer())).andExpect(status().isOk());
        mvc.perform(post("/api/v1/tenancies/" + tenancy + "/confirm").header("Authorization", ravi.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"termsVersion\":1}"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        return new Scenario(asha, ravi, tenancy);
    }

    /** Asha records everything good except item 1 (worn), completes; Ravi accepts and signs, which locks it. */
    private String lockedMoveIn(Scenario s) throws Exception {
        MvcResult started = mvc.perform(post(base(s) + "/inspections").header("Authorization", s.asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"MOVE_IN\"}"))
                .andExpect(status().isCreated()).andReturn();
        String id = JsonPath.read(json(started), "$.summary.id");
        List<String> items = JsonPath.read(json(started), "$.rooms[*].items[*].id");
        for (int i = 0; i < items.size(); i++) {
            mvc.perform(patch(inspection(s, id) + "/items/" + items.get(i)).header("Authorization", s.asha.bearer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(i == 1 ? "{\"condition\":\"WORN\"}" : "{\"condition\":\"GOOD\"}"))
                    .andExpect(status().isOk());
        }
        mvc.perform(post(inspection(s, id) + "/complete").header("Authorization", s.asha.bearer())).andExpect(status().isOk());
        mvc.perform(post(inspection(s, id) + "/review/accept-remaining").header("Authorization", s.ravi.bearer()));
        mvc.perform(post(inspection(s, id) + "/sign").header("Authorization", s.ravi.bearer()))
                .andExpect(jsonPath("$.summary.status").value("LOCKED"));
        return id;
    }

    private static String base(Scenario s) {
        return "/api/v1/tenancies/" + s.tenancy;
    }

    private static String inspection(Scenario s, String id) {
        return base(s) + "/inspections/" + id;
    }

    private ResultActions overview(TestUser user, Scenario s) throws Exception {
        return mvc.perform(get(base(s) + "/move-out").header("Authorization", user.bearer())).andExpect(status().isOk());
    }

    private ResultActions rent(TestUser user, Scenario s) throws Exception {
        return mvc.perform(get(base(s) + "/rent").header("Authorization", user.bearer())).andExpect(status().isOk());
    }

    private ResultActions notice(TestUser user, Scenario s, String date) throws Exception {
        return mvc.perform(post(base(s) + "/notice").header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"moveOutDate\":\"" + date + "\",\"note\":\"Moving cities\"}"));
    }

    private ResultActions startMoveOut(TestUser user, Scenario s) throws Exception {
        return mvc.perform(post(base(s) + "/inspections").header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"MOVE_OUT\"}"));
    }
}
