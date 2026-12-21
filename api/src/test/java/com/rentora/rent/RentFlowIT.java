package com.rentora.rent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.rent.gateway.GatewaySignatures;
import com.rentora.rent.gateway.PaymentGateway;
import com.rentora.rent.gateway.SimulatedGateway;
import com.rentora.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/** M5 acceptance: charges, the ledger, online and offline payments, webhooks, reconciliation, receipts, reminders. */
class RentFlowIT extends IntegrationTest {

    /** 10 Feb 2027, noon in India. */
    private static final Instant FEB_10 = Instant.parse("2027-02-10T06:30:00Z");
    private static final String SIM_WEBHOOK_SECRET = "dev-only-simulated-webhook-secret";

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private PaymentGateway gateway;

    @Autowired
    private PaymentReconciler reconciler;

    @Autowired
    private RentReminders reminders;

    @Test
    void chargesAppearOnceEvenUnderConcurrentLoadsAndTheBooksBalance() throws Exception {
        Scenario s = activeTenancy();
        clock.setTo(FEB_10);

        // Eight simultaneous page loads all try to create the same charges.
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<Integer>> loads = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Callable<Integer> load = () -> mvc.perform(get(rent(s)).header("Authorization", s.asha.bearer()))
                    .andReturn().getResponse().getStatus();
            loads.add(pool.submit(load));
        }
        for (Future<Integer> load : loads) {
            assertThat(load.get()).isEqualTo(200);
        }
        pool.shutdown();

        overview(s.asha, s)
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.gateway").value("SIMULATED"))
                .andExpect(jsonPath("$.charges.length()").value(3))
                .andExpect(jsonPath("$.charges[0].label").value("Rent · Mar 2027"))
                .andExpect(jsonPath("$.charges[0].status").value("UPCOMING"))
                .andExpect(jsonPath("$.charges[1].status").value("OVERDUE"))
                .andExpect(jsonPath("$.charges[2].label").value("Security deposit"))
                .andExpect(jsonPath("$.totals.dueNowPaise").value(7_200_000))
                .andExpect(jsonPath("$.totals.payablePaise").value(9_000_000))
                .andExpect(jsonPath("$.nextDue.label").value("Security deposit"))
                .andExpect(jsonPath("$.ledger.balanced").value(true))
                .andExpect(jsonPath("$.ledger.entries").value(3))
                .andExpect(jsonPath("$.ledger.balances.TENANT_RECEIVABLE").value(9_000_000))
                .andExpect(jsonPath("$.ledger.balances.RENT_INCOME").value(-3_600_000))
                .andExpect(jsonPath("$.ledger.balances.DEPOSIT_LIABILITY").value(-5_400_000))
                .andExpect(jsonPath("$.permissions.canPayOnline").value(true));
        overview(s.ravi, s).andExpect(jsonPath("$.permissions.canPayOnline").value(false))
                .andExpect(jsonPath("$.permissions.isLandlord").value(true));
        assertThat(jdbc.queryForObject("select count(*) from rent_charges where tenancy_id = ?::uuid", Long.class, s.tenancy))
                .isEqualTo(3);

        // The ledger can't be edited, and an unbalanced entry can't be committed even with direct SQL.
        assertThatThrownBy(() -> jdbc.update("update journal_lines set debit_paise = 1 where debit_paise > 0"))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("delete from rent_charges")).hasMessageContaining("append-only");
        assertThatThrownBy(() -> transactions.executeWithoutResult(tx -> {
            UUID entry = UUID.randomUUID();
            jdbc.update("""
                    insert into journal_entries (id, tenancy_id, kind, reference_id, effective_date, description, posted_at)
                    values (?, ?::uuid, 'RENT_CHARGE', ?, current_date, 'forged', now())""", entry, s.tenancy, UUID.randomUUID());
            jdbc.update("insert into journal_lines (id, entry_id, account, debit_paise) values (?, ?, 'TENANT_RECEIVABLE', 100)",
                    UUID.randomUUID(), entry);
            jdbc.update("insert into journal_lines (id, entry_id, account, credit_paise) values (?, ?, 'RENT_INCOME', 99)",
                    UUID.randomUUID(), entry);
        })).rootCause().hasMessageContaining("unbalanced");
    }

    @Test
    void tenantPaysOnlineAndGetsAReceipt() throws Exception {
        Scenario s = activeTenancy();
        clock.setTo(FEB_10);

        order(s.ravi, s, 100_000).andExpect(status().isForbidden());
        order(s.asha, s, 9_000_001).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("You can pay at most ₹90,000 right now."));

        MvcResult created = order(s.asha, s, 7_200_000).andExpect(status().isCreated())
                .andExpect(jsonPath("$.gateway").value("SIMULATED"))
                .andExpect(jsonPath("$.orderId").value(matchesPattern("order_sim_[0-9a-f]+")))
                .andExpect(jsonPath("$.payerName").value("Asha Rao"))
                .andReturn();
        String paymentId = JsonPath.read(json(created), "$.paymentId");
        String orderId = JsonPath.read(json(created), "$.orderId");

        // Ravi can't pay Asha's order through the simulator.
        simulate(s.ravi, orderId, true).andExpect(status().isNotFound());
        long eventsBefore = alreadyCapturedEvents();
        MvcResult paid = simulate(s.asha, orderId, true).andExpect(jsonPath("$.succeeded").value(true)).andReturn();
        String gatewayPaymentId = JsonPath.read(json(paid), "$.gatewayPaymentId");
        String signature = JsonPath.read(json(paid), "$.signature");

        checkout(s.asha, s, paymentId, orderId, gatewayPaymentId, "0".repeat(64)).andExpect(status().isBadRequest());
        checkout(s.asha, s, paymentId, orderId, gatewayPaymentId, signature).andExpect(status().isOk())
                .andExpect(jsonPath("$.payments[0].status").value("CAPTURED"))
                .andExpect(jsonPath("$.payments[0].receiptNumber").value(matchesPattern("RNT-\\d{6}")))
                .andExpect(jsonPath("$.payments[0].gatewayPaymentId").value(gatewayPaymentId))
                .andExpect(jsonPath("$.charges[1].status").value("PAID"))
                .andExpect(jsonPath("$.charges[2].status").value("PAID"))
                .andExpect(jsonPath("$.totals.dueNowPaise").value(0))
                .andExpect(jsonPath("$.totals.depositHeldPaise").value(5_400_000))
                .andExpect(jsonPath("$.nextDue.label").value("Rent · Mar 2027"))
                .andExpect(jsonPath("$.ledger.balances.GATEWAY_CLEARING").value(7_200_000))
                .andExpect(jsonPath("$.ledger.balances.TENANT_RECEIVABLE").value(1_800_000))
                .andExpect(jsonPath("$.ledger.balanced").value(true))
                // Chronological: deposit, Feb rent, this payment (10 Feb), then March's rent.
                .andExpect(jsonPath("$.statement[2].paidPaise").value(7_200_000))
                .andExpect(jsonPath("$.statement[2].balancePaise").value(0))
                .andExpect(jsonPath("$.statement[3].balancePaise").value(1_800_000));
        // A repeat of the callback (double click, retry) changes nothing.
        checkout(s.asha, s, paymentId, orderId, gatewayPaymentId, signature).andExpect(status().isOk())
                .andExpect(jsonPath("$.ledger.entries").value(4));

        // Razorpay's webhook for the same payment arrives a moment later and is recognised as already applied.
        assertThat(awaitWebhookAfter(eventsBefore)).isTrue();
        verify(rentMailer).receiptIssued(eq(s.asha.email()), eq("Asha Rao"), eq("Koramangala 1BHK"), eq("₹72,000"), anyString(), anyString());
        verify(rentMailer).receiptIssued(eq(s.ravi.email()), eq("Ravi Kumar"), anyString(), eq("₹72,000"), anyString(), anyString());

        String text = receiptText(s.ravi, s, paymentId);
        assertThat(text).contains("RENT RECEIPT", "₹72,000", "Rupees Seventy-Two Thousand Only", "Asha Rao (tenant)",
                "Ravi Kumar (landlord)", "Security deposit", "₹54,000", "Rent · Feb 2027", "₹18,000", gatewayPaymentId);
        assertThat(text).doesNotContain("VOID");
    }

    @Test
    void webhooksAreAuthenticatedDeduplicatedAndAmountChecked() throws Exception {
        Scenario s = activeTenancy();
        clock.setTo(FEB_10);
        MvcResult created = order(s.asha, s, 1_800_000).andExpect(status().isCreated()).andReturn();
        String orderId = JsonPath.read(json(created), "$.orderId");
        String evt = "evt_" + UUID.randomUUID() + "_";

        webhook(capturedEvent(orderId, evt + "pay_wrong", 100), evt + "1", "not-a-signature").andExpect(status().isBadRequest());
        webhook(capturedEvent(orderId, evt + "pay_wrong", 100), evt + "1", null).andExpect(status().isBadRequest());
        webhookSigned(capturedEvent(orderId, evt + "pay_wrong", 100), evt + "1")
                .andExpect(jsonPath("$.status").value("rejected: amount mismatch"));
        assertThat(paymentStatus(orderId)).isEqualTo("CREATED");

        webhookSigned(capturedEvent(orderId, evt + "pay_good", 1_800_000), evt + "2").andExpect(jsonPath("$.status").value("captured"));
        webhookSigned(capturedEvent(orderId, evt + "pay_good", 1_800_000), evt + "2").andExpect(jsonPath("$.status").value("duplicate"));
        webhookSigned(capturedEvent(orderId, evt + "pay_good", 1_800_000), evt + "3").andExpect(jsonPath("$.status").value("already captured"));
        webhookSigned(failedEvent(orderId, evt + "pay_late"), evt + "4").andExpect(jsonPath("$.status").value("ignored: payment not open"));
        webhookSigned(capturedEvent("order_unknown", "pay_x", 5), evt + "5").andExpect(jsonPath("$.status").value("ignored: unknown order"));

        assertThat(paymentStatus(orderId)).isEqualTo("CAPTURED");
        assertThat(jdbc.queryForObject("""
                select count(*) from journal_entries where tenancy_id = ?::uuid and kind = 'ONLINE_PAYMENT'""", Long.class, s.tenancy))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from receipts where tenancy_id = ?::uuid", Long.class, s.tenancy)).isEqualTo(1);
    }

    @Test
    void failedPaymentsAreShownAndMissedWebhooksAreReconciled() throws Exception {
        Scenario s = activeTenancy();
        clock.setTo(FEB_10);
        SimulatedGateway simulated = (SimulatedGateway) gateway;

        String declined = JsonPath.read(json(order(s.asha, s, 1_800_000).andReturn()), "$.orderId");
        simulate(s.asha, declined, false).andExpect(jsonPath("$.succeeded").value(false))
                .andExpect(jsonPath("$.error").value("Payment declined by the simulated bank"));
        overview(s.asha, s).andExpect(jsonPath("$.payments[0].status").value("FAILED"))
                .andExpect(jsonPath("$.payments[0].failureReason").value("Payment declined by the simulated bank"))
                .andExpect(jsonPath("$.totals.dueNowPaise").value(7_200_000));

        // Paid at the gateway, but the browser closed and the webhook never came.
        String missed = JsonPath.read(json(order(s.asha, s, 5_400_000).andReturn()), "$.orderId");
        simulated.pay(missed, true);
        String abandoned = JsonPath.read(json(order(s.asha, s, 100_000).andReturn()), "$.orderId");

        // (Other tests' orders share the database, so only this test's orders are checked by status.)
        reconciler.reconcile();
        assertThat(paymentStatus(missed)).isEqualTo("CREATED"); // too recent to chase
        clock.setTo(FEB_10.plus(Duration.ofMinutes(15)));
        assertThat(reconciler.reconcile().captured()).isPositive();
        assertThat(paymentStatus(missed)).isEqualTo("CAPTURED");
        assertThat(paymentStatus(abandoned)).isEqualTo("CREATED"); // not expired yet

        clock.setTo(FEB_10.plus(Duration.ofHours(25)));
        assertThat(reconciler.reconcile().expired()).isPositive();
        assertThat(paymentStatus(abandoned)).isEqualTo("FAILED");
        overview(s.asha, s).andExpect(jsonPath("$.payments[?(@.failureReason == 'Payment was not completed')]").exists())
                .andExpect(jsonPath("$.totals.depositHeldPaise").value(5_400_000))
                .andExpect(jsonPath("$.ledger.balanced").value(true));
    }

    @Test
    void offlinePaymentsNeedTheLandlordAndCanBeVoided() throws Exception {
        Scenario s = activeTenancy();
        clock.setTo(FEB_10);

        offline(s.asha, s, 5_400_000, "UPI", "2027-02-01", "UTR 7012").andExpect(status().isCreated())
                .andExpect(jsonPath("$.payments[0].status").value("PENDING_CONFIRMATION"))
                .andExpect(jsonPath("$.payments[0].canConfirm").value(false))
                .andExpect(jsonPath("$.totals.dueNowPaise").value(7_200_000));
        verify(rentMailer).paymentReported(eq(s.ravi.email()), eq("Ravi Kumar"), eq("Asha Rao"), anyString(), eq("₹54,000"), anyString());
        String reported = JsonPath.read(json(overview(s.ravi, s).andExpect(jsonPath("$.payments[0].canConfirm").value(true)).andReturn()),
                "$.payments[0].id");

        decide(s.asha, s, reported, "confirm", null).andExpect(status().isForbidden());
        decide(s.ravi, s, reported, "confirm", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.payments[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.payments[0].receiptNumber").exists())
                .andExpect(jsonPath("$.ledger.balances.LANDLORD_DIRECT").value(5_400_000))
                .andExpect(jsonPath("$.totals.depositHeldPaise").value(5_400_000));
        decide(s.ravi, s, reported, "confirm", null).andExpect(status().isConflict());

        // The landlord's own record counts at once; with one tenant, the payer is implied.
        offline(s.ravi, s, 500_000, "CASH", "2027-02-09", null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.payments[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.payments[0].payerName").value("Asha Rao"))
                .andExpect(jsonPath("$.charges[1].status").value("OVERDUE"))
                .andExpect(jsonPath("$.charges[1].paidPaise").value(500_000))
                .andExpect(jsonPath("$.totals.dueNowPaise").value(1_300_000));
        String cash = JsonPath.read(json(overview(s.ravi, s).andReturn()), "$.payments[0].id");

        offline(s.asha, s, 100_000, "UPI", "2027-03-01", null).andExpect(status().isBadRequest()); // future date
        offline(s.asha, s, 50, "UPI", "2027-02-09", null).andExpect(status().isBadRequest()); // under ₹1
        offline(s.asha, s, 100_000, "CASH", "2027-02-09", null).andExpect(status().isCreated());
        String wrong = JsonPath.read(json(overview(s.ravi, s).andReturn()), "$.payments[0].id");
        decide(s.ravi, s, wrong, "reject", "").andExpect(status().isBadRequest());
        decide(s.ravi, s, wrong, "reject", "I didn't receive this").andExpect(jsonPath("$.payments[0].status").value("REJECTED"))
                .andExpect(jsonPath("$.payments[0].decisionReason").value("I didn't receive this"));

        decide(s.ravi, s, cash, "void", "Entered twice").andExpect(status().isOk())
                .andExpect(jsonPath("$.payments[?(@.id == '" + cash + "')].status").value(hasItem("VOIDED")))
                .andExpect(jsonPath("$.totals.dueNowPaise").value(1_800_000))
                .andExpect(jsonPath("$.ledger.balances.LANDLORD_DIRECT").value(5_400_000))
                .andExpect(jsonPath("$.ledger.balanced").value(true))
                .andExpect(jsonPath("$.statement[?(@.kind == 'PAYMENT_VOID')].chargedPaise").value(hasItem(500_000)));
        decide(s.ravi, s, cash, "void", "again").andExpect(status().isConflict());
        assertThat(receiptText(s.asha, s, cash)).contains("VOID", "Entered twice", "Rupees Five Thousand Only");

        List<String> actions = JsonPath.read(json(mvc.perform(get("/api/v1/tenancies/" + s.tenancy + "/activity")
                .header("Authorization", s.asha.bearer())).andReturn()), "$[*].action");
        assertThat(actions).contains("RENT_PAYMENT_REPORTED", "RENT_PAYMENT_RECEIVED", "RENT_PAYMENT_REJECTED", "RENT_PAYMENT_VOIDED");
    }

    @Test
    void theDailyJobSendsEachReminderOnce() throws Exception {
        Scenario s = activeTenancy();
        // 2 March: the deposit and February's rent are long overdue (outside the reminder window, so no burst
        // of old reminders); March's rent is due in three days.
        clock.setTo(Instant.parse("2027-03-02T04:00:00Z"));
        offline(s.ravi, s, 7_200_000, "BANK_TRANSFER", "2027-02-05", "NEFT").andExpect(status().isCreated());

        reminders.run();
        verify(rentMailer).reminder(eq(s.asha.email()), eq("Asha Rao"), eq("Koramangala 1BHK"),
                eq(List.of("Rent · Mar 2027: ₹18,000 due 5 Mar 2027")), eq(false), anyString());
        reminders.run();
        verify(rentMailer, times(1)).reminder(eq(s.asha.email()), any(), any(), anyList(), eq(false), any());

        clock.setTo(Instant.parse("2027-03-08T04:00:00Z"));
        reminders.run();
        verify(rentMailer).reminder(eq(s.asha.email()), any(), any(), eq(List.of("Rent · Mar 2027: ₹18,000 due 5 Mar 2027")),
                eq(true), any());
        verify(rentMailer).overdueNotice(eq(s.ravi.email()), eq("Ravi Kumar"), any(), anyList(), any());

        // Paid in full: the 10-day final notice is not sent.
        offline(s.ravi, s, 1_800_000, "UPI", "2027-03-08", null).andExpect(status().isCreated());
        clock.setTo(Instant.parse("2027-03-16T04:00:00Z"));
        reminders.run();
        verify(rentMailer, times(1)).reminder(eq(s.asha.email()), any(), any(), anyList(), eq(true), any());
        verify(rentMailer, never()).reminder(eq(s.ravi.email()), any(), any(), anyList(), any(Boolean.class), any());
    }

    @Test
    void outsidersGet404AndRentWaitsForAnActiveTenancy() throws Exception {
        Scenario s = activeTenancy();
        TestUser stranger = newUser("Stranger");
        mvc.perform(get(rent(s)).header("Authorization", stranger.bearer())).andExpect(status().isNotFound());
        mvc.perform(get(rent(s) + "/payments/" + UUID.randomUUID() + "/receipt.pdf").header("Authorization", s.asha.bearer()))
                .andExpect(status().isNotFound());

        TestUser solo = newUser("Solo Tenant");
        String draft = createTenancy(solo);
        mvc.perform(get("/api/v1/tenancies/" + draft + "/rent").header("Authorization", solo.bearer()))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.charges.length()").value(0))
                .andExpect(jsonPath("$.permissions.canPayOnline").value(false));
        mvc.perform(post("/api/v1/tenancies/" + draft + "/rent/orders").header("Authorization", solo.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amountPaise\":100000}"))
                .andExpect(status().isConflict());
    }

    // ---- helpers ----

    private record Scenario(TestUser asha, TestUser ravi, String tenancy) {}

    /** Asha (tenant) and Ravi (landlord): ₹18,000 a month due on the 5th, ₹54,000 deposit, from 1 Feb 2027. */
    private Scenario activeTenancy() throws Exception {
        TestUser asha = newUser("Asha Rao");
        TestUser ravi = newUser("Ravi Kumar");
        String tenancy = createTenancy(asha);
        String token = JsonPath.read(json(mvc.perform(post("/api/v1/tenancies/" + tenancy + "/invites")
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"LANDLORD\"}"))
                .andReturn()), "$.token");
        mvc.perform(post("/api/v1/invites/" + token + "/accept").header("Authorization", ravi.bearer())).andExpect(status().isOk());
        mvc.perform(post("/api/v1/tenancies/" + tenancy + "/confirm")
                        .header("Authorization", ravi.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"termsVersion\":1}"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        return new Scenario(asha, ravi, tenancy);
    }

    private String createTenancy(TestUser tenant) throws Exception {
        return JsonPath.read(json(mvc.perform(post("/api/v1/tenancies")
                        .header("Authorization", tenant.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"myRole":"TENANT","layout":"BHK_1",
                                 "property":{"nickname":"Koramangala 1BHK","addressLine1":"12, 4th Cross",
                                   "city":"Bengaluru","state":"Karnataka","pincode":"560034","propertyType":"APARTMENT"},
                                 "terms":{"monthlyRentPaise":1800000,"securityDepositPaise":5400000,"rentDueDay":5,
                                   "startDate":"2027-02-01","noticePeriodDays":30}}
                                """))
                .andExpect(status().isCreated())
                .andReturn()), "$.id");
    }

    private static String rent(Scenario s) {
        return "/api/v1/tenancies/" + s.tenancy + "/rent";
    }

    private ResultActions overview(TestUser user, Scenario s) throws Exception {
        return mvc.perform(get(rent(s)).header("Authorization", user.bearer())).andExpect(status().isOk());
    }

    private ResultActions order(TestUser user, Scenario s, long paise) throws Exception {
        return mvc.perform(post(rent(s) + "/orders").header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"amountPaise\":" + paise + "}"));
    }

    private ResultActions simulate(TestUser user, String orderId, boolean succeed) throws Exception {
        return mvc.perform(post("/api/v1/payments/simulator/" + orderId).header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"succeed\":" + succeed + "}"));
    }

    private ResultActions checkout(TestUser user, Scenario s, String paymentId, String orderId, String gatewayPaymentId,
            String signature) throws Exception {
        return mvc.perform(post(rent(s) + "/payments/" + paymentId + "/checkout").header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"gatewayOrderId\":\"%s\",\"gatewayPaymentId\":\"%s\",\"signature\":\"%s\"}"
                        .formatted(orderId, gatewayPaymentId, signature)));
    }

    private ResultActions offline(TestUser user, Scenario s, long paise, String method, String paidOn, String reference)
            throws Exception {
        return mvc.perform(post(rent(s) + "/payments").header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amountPaise\":%d,\"method\":\"%s\",\"paidOn\":\"%s\"%s}".formatted(paise, method, paidOn,
                        reference == null ? "" : ",\"reference\":\"" + reference + "\"")));
    }

    private ResultActions decide(TestUser user, Scenario s, String paymentId, String action, String reason) throws Exception {
        return mvc.perform(post(rent(s) + "/payments/" + paymentId + "/" + action).header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(reason == null ? "{}" : "{\"reason\":\"" + reason + "\"}"));
    }

    private String receiptText(TestUser user, Scenario s, String paymentId) throws Exception {
        byte[] pdf = mvc.perform(get(rent(s) + "/payments/" + paymentId + "/receipt.pdf").header("Authorization", user.bearer()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            return new PDFTextStripper().getText(document);
        }
    }

    private ResultActions webhook(String body, String eventId, String signature) throws Exception {
        var request = post("/api/v1/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("X-Razorpay-Event-Id", eventId);
        if (signature != null) {
            request.header("X-Razorpay-Signature", signature);
        }
        return mvc.perform(request);
    }

    private ResultActions webhookSigned(String body, String eventId) throws Exception {
        return webhook(body, eventId, GatewaySignatures.webhook(SIM_WEBHOOK_SECRET, body.getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isOk());
    }

    private static String capturedEvent(String orderId, String paymentId, long amount) {
        return """
                {"entity":"event","event":"payment.captured","payload":{"payment":{"entity":{"id":"%s","order_id":"%s",
                "status":"captured","amount":%d,"currency":"INR","error_description":null}}}}""".formatted(paymentId, orderId, amount);
    }

    private static String failedEvent(String orderId, String paymentId) {
        return """
                {"entity":"event","event":"payment.failed","payload":{"payment":{"entity":{"id":"%s","order_id":"%s",
                "status":"failed","amount":1,"currency":"INR","error_description":"Declined"}}}}""".formatted(paymentId, orderId);
    }

    private String paymentStatus(String orderId) {
        return jdbc.queryForObject("select status from payments where gateway_order_id = ?", String.class, orderId);
    }

    private long alreadyCapturedEvents() {
        return jdbc.queryForObject("select count(*) from gateway_events where outcome = 'already captured'", Long.class);
    }

    /** The simulated gateway delivers its webhook shortly after checkout; wait until it has been handled. */
    private boolean awaitWebhookAfter(long before) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < deadline) {
            if (alreadyCapturedEvents() > before) {
                return true;
            }
            Thread.sleep(100);
        }
        return false;
    }
}
