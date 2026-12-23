package com.rentora.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.inspection.TestImages;
import com.rentora.support.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** M7 acceptance: deposit settlement from draft to refund (or balance), with disputes, deadline and evidence. */
class SettlementFlowIT extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void deductionsWithEvidenceAreNegotiatedAndTheRefundConfirmed() throws Exception {
        Scenario s = activeTenancy();
        clock.setTo(Instant.parse("2027-02-01T06:30:00Z"));
        pay(s, 7_200_000, "2027-02-01"); // deposit and February
        lockedInspection(s, "MOVE_IN", false);
        clock.setTo(Instant.parse("2027-04-02T06:30:00Z"));
        pay(s, 3_600_000, "2027-04-01"); // March and April

        // A repair during the stay, paid for by the landlord.
        String ticket = JsonPath.read(json(mvc.perform(post(base(s) + "/repairs").header("Authorization", s.asha.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Wardrobe door broken\",\"description\":\"Hinge came off\",\"category\":\"FURNITURE\",\"urgency\":\"LOW\"}"))
                .andReturn()), "$.summary.id");
        mvc.perform(post(base(s) + "/repairs/" + ticket + "/resolve").header("Authorization", s.ravi.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"costPaise\":120000,\"costBorneBy\":\"LANDLORD\"}")).andExpect(status().isOk());

        settlement(s.ravi, s).andExpect(jsonPath("$.exists").value(false))
                .andExpect(jsonPath("$.actions.start").value(false))
                .andExpect(jsonPath("$.blockedReason").value(containsString("move-out inspection")));
        clock.setTo(Instant.parse("2027-04-20T06:30:00Z"));
        String damaged = lockedInspection(s, "MOVE_OUT", true);

        mvc.perform(post(base(s) + "/settlement").header("Authorization", s.asha.bearer())).andExpect(status().isForbidden());
        mvc.perform(post(base(s) + "/settlement").header("Authorization", s.ravi.bearer())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.suggestions[0].itemId").value(damaged))
                .andExpect(jsonPath("$.suggestions[0].after").value("DAMAGED"))
                .andExpect(jsonPath("$.repairs[0].number").value(1))
                .andExpect(jsonPath("$.totals.depositPaise").value(5_400_000))
                .andExpect(jsonPath("$.totals.depositPaidPaise").value(5_400_000))
                .andExpect(jsonPath("$.totals.owedPaise").value(0))
                .andExpect(jsonPath("$.totals.netPaise").value(5_400_000));
        mvc.perform(post(base(s) + "/settlement").header("Authorization", s.ravi.bearer())).andExpect(status().isConflict());

        claim(s, "{\"kind\":\"DAMAGE\",\"description\":\"Item damaged\",\"amountPaise\":100,\"inspectionItemId\":\"" + UUID.randomUUID() + "\"}")
                .andExpect(status().isBadRequest());
        claim(s, "{\"kind\":\"DAMAGE\",\"description\":\"Deep scratch on the shoe rack\",\"amountPaise\":500000,\"inspectionItemId\":\"" + damaged + "\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.claims[0].item.before").value("GOOD"))
                .andExpect(jsonPath("$.claims[0].item.after").value("DAMAGED"))
                .andExpect(jsonPath("$.claims[0].item.afterPhotos.length()").value(1))
                .andExpect(jsonPath("$.suggestions.length()").value(0));
        claim(s, "{\"kind\":\"CLEANING\",\"description\":\"Deep cleaning\",\"amountPaise\":200000}").andExpect(status().isCreated());
        MvcResult third = claim(s, "{\"kind\":\"REPAIR\",\"description\":\"Wardrobe hinge\",\"amountPaise\":120000,\"repairTicketId\":\"" + ticket + "\"}")
                .andExpect(jsonPath("$.claims[2].repair.costPaise").value(120000)).andReturn();
        String repairClaim = JsonPath.read(json(third), "$.claims[2].id");
        String cleaning = JsonPath.read(json(third), "$.claims[1].id");
        String damage = JsonPath.read(json(third), "$.claims[0].id");
        // On reflection the landlord paid for the hinge already: drop it; and cleaning was quoted at ₹3,000.
        mvc.perform(delete(base(s) + "/settlement/claims/" + repairClaim).header("Authorization", s.ravi.bearer()))
                .andExpect(jsonPath("$.claims.length()").value(2));
        mvc.perform(put(base(s) + "/settlement/claims/" + cleaning).header("Authorization", s.ravi.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"kind\":\"CLEANING\",\"description\":\"Deep cleaning (quote attached)\",\"amountPaise\":300000}"))
                .andExpect(jsonPath("$.totals.deductionsPaise").value(800_000))
                .andExpect(jsonPath("$.totals.netPaise").value(4_600_000));

        // The tenant doesn't see a draft.
        settlement(s.asha, s).andExpect(jsonPath("$.status").value("DRAFT")).andExpect(jsonPath("$.claims.length()").value(0))
                .andExpect(jsonPath("$.blockedReason").value(containsString("preparing")));
        mvc.perform(get(base(s) + "/settlement/statement.pdf").header("Authorization", s.asha.bearer())).andExpect(status().isNotFound());

        mvc.perform(post(base(s) + "/settlement/propose").header("Authorization", s.ravi.bearer()))
                .andExpect(jsonPath("$.status").value("PROPOSED"))
                .andExpect(jsonPath("$.responseDueAt").exists());
        verify(settlementMailer).update(eq(s.asha.email()), eq("Asha Rao"), any(), eq("Ravi Kumar proposed the deposit settlement"),
                contains("2 deductions totalling ₹8,000"), contains("/settlement"));
        claim(s, "{\"kind\":\"OTHER\",\"description\":\"Late addition\",\"amountPaise\":10000}").andExpect(status().isConflict());

        respond(s, cleaning, "{\"decision\":\"ACCEPT\"}").andExpect(jsonPath("$.claims[1].status").value("ACCEPTED"))
                .andExpect(jsonPath("$.claims[1].respondedByName").value("Asha Rao"));
        respond(s, damage, "{\"decision\":\"DISPUTE\"}").andExpect(status().isBadRequest());
        respond(s, damage, "{\"decision\":\"DISPUTE\",\"reason\":\"Was already scuffed\",\"counterPaise\":600000}").andExpect(status().isBadRequest());
        respond(s, damage, "{\"decision\":\"DISPUTE\",\"reason\":\"A scuff, not a deep scratch\",\"counterPaise\":150000}")
                .andExpect(jsonPath("$.claims[0].status").value("DISPUTED"))
                .andExpect(jsonPath("$.claims[0].actions.revise").value(false));
        mvc.perform(post(base(s) + "/settlement/finalize").header("Authorization", s.ravi.bearer())).andExpect(status().isConflict());

        revise(s, damage, 300_000).andExpect(jsonPath("$.claims[0].status").value("PENDING"))
                .andExpect(jsonPath("$.claims[0].originalPaise").value(500_000));
        respond(s, damage, "{\"decision\":\"DISPUTE\",\"reason\":\"Still too much\",\"counterPaise\":200000}").andExpect(status().isOk());
        revise(s, damage, 200_000)
                .andExpect(jsonPath("$.status").value("AGREED"))
                .andExpect(jsonPath("$.agreementBasis").value("ALL_ACCEPTED"))
                .andExpect(jsonPath("$.claims[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$.totals.frozen").value(true))
                .andExpect(jsonPath("$.totals.deductionsPaise").value(500_000))
                .andExpect(jsonPath("$.totals.netPaise").value(4_900_000))
                .andExpect(jsonPath("$.recordHash").value(Matchers.matchesPattern("[0-9a-f]{64}")))
                .andExpect(jsonPath("$.actions.recordRefund").value(true));

        // Agreed deductions are frozen, and show up in the rent statement and the books.
        assertThatThrownBy(() -> jdbc.update("update settlement_claims set amount_paise = 100")).hasMessageContaining("agreed");
        rent(s.asha, s).andExpect(jsonPath("$.charges[?(@.kind == 'DEDUCTION')].amountPaise").value(Matchers.containsInAnyOrder(200_000, 300_000)))
                .andExpect(jsonPath("$.ledger.balanced").value(true))
                .andExpect(jsonPath("$.ledger.balances.DEPOSIT_LIABILITY").value(0))
                .andExpect(jsonPath("$.ledger.balances.DEDUCTIONS").value(-500_000))
                .andExpect(jsonPath("$.ledger.balances.TENANT_RECEIVABLE").value(-4_900_000))
                .andExpect(jsonPath("$.totals.depositHeldPaise").value(0));

        refund(s.asha, s, "2027-04-21").andExpect(status().isForbidden());
        refund(s.ravi, s, "2030-01-01").andExpect(status().isBadRequest());
        refund(s.ravi, s, "2027-04-20").andExpect(jsonPath("$.status").value("REFUND_SENT"))
                .andExpect(jsonPath("$.refund.amountPaise").value(4_900_000))
                .andExpect(jsonPath("$.actions.recordRefund").value(false));
        settlement(s.asha, s).andExpect(jsonPath("$.actions.confirmRefund").value(true));

        mvc.perform(post(base(s) + "/settlement/refund/not-received").header("Authorization", s.asha.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        mvc.perform(post(base(s) + "/settlement/refund/not-received").header("Authorization", s.asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Nothing in my account yet\"}"))
                .andExpect(jsonPath("$.status").value("AGREED"))
                .andExpect(jsonPath("$.refund.status").value("NOT_RECEIVED"));
        rent(s.asha, s).andExpect(jsonPath("$.ledger.balances.TENANT_RECEIVABLE").value(-4_900_000))
                .andExpect(jsonPath("$.statement[?(@.kind == 'REFUND_REVERSAL')]").exists());

        refund(s.ravi, s, "2027-04-20").andExpect(jsonPath("$.status").value("REFUND_SENT"));
        mvc.perform(post(base(s) + "/settlement/refund/confirm").header("Authorization", s.ravi.bearer())).andExpect(status().isForbidden());
        mvc.perform(post(base(s) + "/settlement/refund/confirm").header("Authorization", s.asha.bearer()))
                .andExpect(jsonPath("$.status").value("SETTLED"))
                .andExpect(jsonPath("$.events[-1].kind").value("SETTLED"));
        mvc.perform(get(base(s)).header("Authorization", s.asha.bearer())).andExpect(jsonPath("$.status").value("ENDED"));
        rent(s.asha, s).andExpect(jsonPath("$.ended").value(true))
                .andExpect(jsonPath("$.ledger.balances.TENANT_RECEIVABLE").value(0))
                .andExpect(jsonPath("$.ledger.balanced").value(true))
                .andExpect(jsonPath("$.permissions.canRecordPayment").value(false));

        String text = statement(s.asha, s);
        assertThat(text).contains("DEPOSIT SETTLEMENT STATEMENT", "SETTLED", "Refund due to the tenants", "₹49,000",
                "Deep scratch on the shoe rack", "(was ₹5,000)", "At move-in: Good", "At move-out: Damaged", "Move-out",
                "Confirmed received by the tenants", "Record fingerprint");
        List<String> actions = JsonPath.read(json(mvc.perform(get(base(s) + "/activity").header("Authorization", s.asha.bearer()))
                .andReturn()), "$[*].action");
        assertThat(actions).contains("SETTLEMENT_STARTED", "SETTLEMENT_PROPOSED", "SETTLEMENT_AGREED", "DEPOSIT_REFUND_SENT",
                "DEPOSIT_REFUND_NOT_RECEIVED", "DEPOSIT_REFUND_CONFIRMED", "TENANCY_ENDED");
    }

    @Test
    void unansweredDeductionsAreDeemedAcceptedAndABalanceIsPaidThroughRent() throws Exception {
        Scenario s = activeTenancy();
        clock.setTo(Instant.parse("2027-02-01T06:30:00Z"));
        pay(s, 7_200_000, "2027-02-01"); // March and April stay unpaid
        Instant may2 = Instant.parse("2027-05-02T06:30:00Z");
        clock.setTo(may2);

        mvc.perform(post(base(s) + "/settlement").header("Authorization", s.ravi.bearer())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.totals.owedPaise").value(3_600_000));
        claim(s, "{\"kind\":\"CLEANING\",\"description\":\"Cleaning\",\"amountPaise\":3000000}").andExpect(status().isCreated());
        MvcResult two = claim(s, "{\"kind\":\"OTHER\",\"description\":\"Lost key\",\"amountPaise\":50000}").andReturn();
        String key = JsonPath.read(json(two), "$.claims[1].id");
        mvc.perform(post(base(s) + "/settlement/propose").header("Authorization", s.ravi.bearer())).andExpect(status().isOk());
        respond(s, key, "{\"decision\":\"DISPUTE\",\"reason\":\"I returned both keys\"}").andExpect(status().isOk());

        mvc.perform(post(base(s) + "/settlement/finalize").header("Authorization", s.ravi.bearer()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(containsString("have until")));
        clock.setTo(may2.plus(Duration.ofDays(8)));
        mvc.perform(post(base(s) + "/settlement/finalize").header("Authorization", s.ravi.bearer()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(containsString("disputed")));
        mvc.perform(post(base(s) + "/settlement/claims/" + key + "/withdraw").header("Authorization", s.ravi.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Found it\"}"))
                .andExpect(jsonPath("$.status").value("PROPOSED"));
        mvc.perform(post(base(s) + "/settlement/finalize").header("Authorization", s.ravi.bearer()))
                .andExpect(jsonPath("$.status").value("AGREED"))
                .andExpect(jsonPath("$.agreementBasis").value("DEADLINE_PASSED"))
                .andExpect(jsonPath("$.claims[0].status").value("DEEMED_ACCEPTED"))
                // 54,000 deposit − 36,000 unpaid rent − 30,000 cleaning = −12,000: the tenants owe.
                .andExpect(jsonPath("$.totals.netPaise").value(-1_200_000))
                .andExpect(jsonPath("$.actions.recordRefund").value(false));
        refund(s.ravi, s, "2027-05-10").andExpect(status().isConflict());
        rent(s.asha, s).andExpect(jsonPath("$.totals.payablePaise").value(1_200_000))
                .andExpect(jsonPath("$.permissions.canPayOnline").value(true));

        // Paying the balance finishes the settlement and ends the tenancy.
        pay(s, 1_200_000, "2027-05-10");
        settlement(s.asha, s).andExpect(jsonPath("$.status").value("SETTLED"));
        mvc.perform(get(base(s)).header("Authorization", s.asha.bearer())).andExpect(jsonPath("$.status").value("ENDED"));
        verify(settlementMailer, atLeastOnce()).update(eq(s.asha.email()), any(), any(), eq("The deposit is settled and the tenancy has ended"),
                any(), any());
        assertThat(statement(s.ravi, s)).contains("SETTLED", "Balance owed",
                "Not answered by the deadline; treated as accepted", "Withdrawn", "I returned both keys");
    }

    @Test
    void withNoDeductionsTheWholeDepositIsDueBackAtOnce() throws Exception {
        Scenario s = activeTenancy();
        clock.setTo(Instant.parse("2027-02-01T06:30:00Z"));
        pay(s, 10_800_000, "2027-02-01"); // deposit and all three months
        clock.setTo(Instant.parse("2027-05-02T06:30:00Z"));
        TestUser stranger = newUser("Stranger");
        mvc.perform(get(base(s) + "/settlement").header("Authorization", stranger.bearer())).andExpect(status().isNotFound());

        mvc.perform(post(base(s) + "/settlement").header("Authorization", s.ravi.bearer())).andExpect(status().isCreated());
        mvc.perform(post(base(s) + "/settlement/propose").header("Authorization", s.ravi.bearer()))
                .andExpect(jsonPath("$.status").value("AGREED"))
                .andExpect(jsonPath("$.totals.netPaise").value(5_400_000))
                .andExpect(jsonPath("$.events[*].kind").value(hasItem("AGREED")));
    }

    // ---- helpers ----

    private record Scenario(TestUser asha, TestUser ravi, String tenancy) {}

    /** ₹18,000 a month due on the 1st, ₹54,000 deposit, 1 Feb to 30 Apr 2027. */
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
                                   "startDate":"2027-02-01","endDate":"2027-04-30","noticePeriodDays":30}}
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

    /** The landlord records money received directly. */
    private void pay(Scenario s, long paise, String paidOn) throws Exception {
        mvc.perform(post(base(s) + "/rent/payments").header("Authorization", s.ravi.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountPaise\":%d,\"method\":\"BANK_TRANSFER\",\"paidOn\":\"%s\"}".formatted(paise, paidOn)))
                .andExpect(status().isCreated());
    }

    /**
     * Asha records every item good (for move-out, the first item damaged with a note and photo), completes;
     * Ravi accepts and signs, which locks it. Returns the damaged item's ID (move-out) or null.
     */
    private String lockedInspection(Scenario s, String type, boolean damageFirst) throws Exception {
        MvcResult started = mvc.perform(post(base(s) + "/inspections").header("Authorization", s.asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"" + type + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        String id = JsonPath.read(json(started), "$.summary.id");
        List<String> items = JsonPath.read(json(started), "$.rooms[*].items[*].id");
        for (int i = 0; i < items.size(); i++) {
            mvc.perform(patch(base(s) + "/inspections/" + id + "/items/" + items.get(i)).header("Authorization", s.asha.bearer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(damageFirst && i == 0 ? "{\"condition\":\"DAMAGED\",\"note\":\"Deep scratch\"}" : "{\"condition\":\"GOOD\"}"))
                    .andExpect(status().isOk());
        }
        if (damageFirst) {
            mvc.perform(MockMvcRequestBuilders
                            .multipart(base(s) + "/inspections/" + id + "/items/" + items.get(0) + "/photos")
                            .file(new MockMultipartFile("file", "scratch.jpg", "image/jpeg",
                                    TestImages.jpeg(64, 48)))
                            .header("Authorization", s.asha.bearer()))
                    .andExpect(status().isCreated());
        }
        mvc.perform(post(base(s) + "/inspections/" + id + "/complete").header("Authorization", s.asha.bearer())).andExpect(status().isOk());
        mvc.perform(post(base(s) + "/inspections/" + id + "/review/accept-remaining").header("Authorization", s.ravi.bearer()));
        mvc.perform(post(base(s) + "/inspections/" + id + "/sign").header("Authorization", s.ravi.bearer()))
                .andExpect(jsonPath("$.summary.status").value("LOCKED"));
        return damageFirst ? items.get(0) : null;
    }

    private static String base(Scenario s) {
        return "/api/v1/tenancies/" + s.tenancy;
    }

    private ResultActions settlement(TestUser user, Scenario s) throws Exception {
        return mvc.perform(get(base(s) + "/settlement").header("Authorization", user.bearer())).andExpect(status().isOk());
    }

    private ResultActions rent(TestUser user, Scenario s) throws Exception {
        return mvc.perform(get(base(s) + "/rent").header("Authorization", user.bearer())).andExpect(status().isOk());
    }

    private ResultActions claim(Scenario s, String body) throws Exception {
        return mvc.perform(post(base(s) + "/settlement/claims").header("Authorization", s.ravi.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions respond(Scenario s, String claimId, String body) throws Exception {
        return mvc.perform(post(base(s) + "/settlement/claims/" + claimId + "/respond").header("Authorization", s.asha.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions revise(Scenario s, String claimId, long paise) throws Exception {
        return mvc.perform(post(base(s) + "/settlement/claims/" + claimId + "/revise").header("Authorization", s.ravi.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"amountPaise\":" + paise + "}"));
    }

    private ResultActions refund(TestUser user, Scenario s, String paidOn) throws Exception {
        return mvc.perform(post(base(s) + "/settlement/refund").header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"method\":\"UPI\",\"paidOn\":\"" + paidOn + "\",\"reference\":\"UTR 99\"}"));
    }

    private String statement(TestUser user, Scenario s) throws Exception {
        byte[] pdf = mvc.perform(get(base(s) + "/settlement/statement.pdf").header("Authorization", user.bearer()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }
}
