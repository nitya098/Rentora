package com.rentora.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.storage.PhotoStorage;
import com.rentora.support.IntegrationTest;
import com.rentora.user.SuspendedUsers;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

/** M13: the demo sandbox is seeded, isolated from real data, sends nothing anywhere, and leaves nothing behind. */
class DemoFlowIT extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate tx;

    @Autowired
    private DemoService demo;

    @Autowired
    private PhotoStorage storage;

    @Autowired
    private SandboxPurge purge;

    @Autowired
    private SuspendedUsers suspended;

    @Autowired
    private MeterRegistry meters;

    record Demo(String token, String email, String tenancyId) {
        String bearer() {
            return "Bearer " + token;
        }
    }

    @Test
    void oneClickGivesALivedInTenancyWithFictionalAccounts() throws Exception {
        mvc.perform(get("/api/v1/demo")).andExpect(jsonPath("$.enabled").value(true)).andExpect(jsonPath("$.lifetimeMinutes").value(120));
        // Like refresh and logout, starting requires the web client header (no background sign-in from other sites).
        mvc.perform(post("/api/v1/demo").contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"TENANT\"}"))
                .andExpect(status().isForbidden());
        long emailsBefore = count("SELECT count(*) FROM outbox_emails");
        double startedBefore = meters.counter("rentora.demo.started", "role", "tenant").count();

        Demo asha = start("TENANT");
        assertThat(meters.counter("rentora.demo.started", "role", "tenant").count()).isEqualTo(startedBefore + 1);
        assertThat(meters.get("rentora.demo.sandboxes").gauge().value()).isGreaterThanOrEqualTo(1);
        assertThat(asha.email()).startsWith("tenant-").endsWith("@demo.rentora.invalid");
        mvc.perform(get("/api/v1/me").header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.displayName").value("Asha Rao"))
                .andExpect(jsonPath("$.demo.role").value("TENANT"))
                .andExpect(jsonPath("$.demo.otherName").value("Ravi Kumar"))
                .andExpect(jsonPath("$.termsAccepted").value(true))
                .andExpect(jsonPath("$.admin").value(false));
        String t = asha.tenancyId();
        mvc.perform(get("/api/v1/tenancies/" + t).header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.property.nickname").value("Indiranagar 2BHK (demo)"))
                .andExpect(jsonPath("$.members.length()").value(2));
        mvc.perform(get("/api/v1/tenancies/" + t + "/inspections").header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$[0].status").value("LOCKED"))
                .andExpect(jsonPath("$[0].photoCount").value(6));
        mvc.perform(get("/api/v1/tenancies/" + t + "/rent").header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.gateway").value("DISABLED"))
                .andExpect(jsonPath("$.permissions.canPayOnline").value(false))
                .andExpect(jsonPath("$.ledger.balanced").value(true))
                .andExpect(jsonPath("$.payments[?(@.status == 'PENDING_CONFIRMATION')]").isNotEmpty())
                .andExpect(jsonPath("$.payments[?(@.receiptNumber)]", Matchers.hasSize(Matchers.greaterThanOrEqualTo(5))));
        mvc.perform(get("/api/v1/tenancies/" + t + "/repairs").header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.tickets.length()").value(2));
        mvc.perform(get("/api/v1/tenancies/" + t + "/agreement").header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.analysis.engine").value("rules"))
                .andExpect(jsonPath("$.ai.enabled").value(false))
                .andExpect(jsonPath("$.questions.length()").value(1));
        // Nothing was emailed: not to the fictional accounts, not to anyone.
        assertThat(count("SELECT count(*) FROM outbox_emails")).isEqualTo(emailsBefore);

        // Switching sides signs in as the landlord of the same tenancy, who has a payment to confirm.
        String switched = JsonPath.read(json(mvc.perform(post("/api/v1/demo/switch").header("Authorization", asha.bearer())
                .header("X-Rentora-Client", "web")).andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", Matchers.containsString("HttpOnly")))
                .andReturn()), "$.accessToken");
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + switched))
                .andExpect(jsonPath("$.displayName").value("Ravi Kumar"))
                .andExpect(jsonPath("$.demo.role").value("LANDLORD"));
        mvc.perform(get("/api/v1/tenancies/" + t + "/rent").header("Authorization", "Bearer " + switched))
                .andExpect(jsonPath("$.permissions.isLandlord").value(true));
    }

    @Test
    void aSandboxCanNeitherReachNorBeReachedByRealAccounts() throws Exception {
        TestUser real = newUser("Meera Nair");
        String realTenancy = createTenancy(real);
        String invite = JsonPath.read(json(mvc.perform(post("/api/v1/tenancies/" + realTenancy + "/invites")
                .header("Authorization", real.bearer()).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"LANDLORD\"}"))
                .andExpect(status().isCreated()).andReturn()), "$.token");
        Demo demoUser = start("TENANT");

        // A demo account can't join a real tenancy, and can't see one.
        mvc.perform(post("/api/v1/invites/" + invite + "/accept").header("Authorization", demoUser.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/tenancies/" + realTenancy).header("Authorization", demoUser.bearer()))
                .andExpect(status().isNotFound());
        // A real account can't see the demo tenancy.
        mvc.perform(get("/api/v1/tenancies/" + demoUser.tenancyId()).header("Authorization", real.bearer()))
                .andExpect(status().isNotFound());
        // Invites, which would reach a real person, are off in a sandbox.
        mvc.perform(post("/api/v1/tenancies/" + demoUser.tenancyId() + "/invites").header("Authorization", demoUser.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"TENANT\",\"email\":\"someone@example.com\"}"))
                .andExpect(status().isConflict());
        // A tenancy a demo account creates is a sandbox tenancy too.
        String own = createTenancy(new TestUser(demoUser.email(), demoUser.token()));
        assertThat(jdbc.queryForObject("SELECT sandbox_id IS NOT NULL FROM tenancies WHERE id = ?::uuid", Boolean.class, own)).isTrue();
        assertThat(jdbc.queryForObject("SELECT sandbox_id IS NULL FROM tenancies WHERE id = ?::uuid", Boolean.class, realTenancy)).isTrue();

        // The database refuses cross-sandbox membership even if the application tried.
        UUID demoUserId = UUID.fromString(JsonPath.read(json(mvc.perform(get("/api/v1/me").header("Authorization", demoUser.bearer())).andReturn()), "$.id"));
        assertThatThrownBy(() -> jdbc.update("INSERT INTO tenancy_members (id, tenancy_id, user_id, role, joined_at) VALUES (?, ?::uuid, ?, 'LANDLORD', now())",
                UUID.randomUUID(), realTenancy, demoUserId)).hasMessageContaining("different sandboxes");
        // Sandbox addresses can't sign in by email, or be registered as real accounts.
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + demoUser.email() + "\"}"))
                .andExpect(status().isAccepted());
        assertThat(count("SELECT count(*) FROM login_challenges WHERE email = ?", demoUser.email())).isZero();
        assertThatThrownBy(() -> jdbc.update("INSERT INTO users (id, email, created_at, updated_at) VALUES (?, 'x@demo.rentora.invalid', now(), now())",
                UUID.randomUUID())).hasMessageContaining("users_sandbox_email");
        // Nothing reaches a payment provider, and the account can't be "deleted" by an email it can't receive.
        mvc.perform(post("/api/v1/tenancies/" + demoUser.tenancyId() + "/rent/orders").header("Authorization", demoUser.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"amountPaise\":2800000}")).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/me/delete/request").header("Authorization", demoUser.bearer())).andExpect(status().isConflict());
        // Administrators don't see demo accounts in the account list, and can't suspend one.
        TestUser admin = login(ADMIN_EMAIL);
        mvc.perform(get("/api/v1/admin/users").param("query", "demo.rentora.invalid").header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(post("/api/v1/admin/users/" + demoUserId + "/suspend").header("Authorization", admin.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"test\"}")).andExpect(status().isNotFound());
    }

    @Test
    void theAiProviderIsNeverCalledFromASandbox() throws Exception {
        when(chatModel.enabled()).thenReturn(true);
        Demo d = start("TENANT");
        mvc.perform(post("/api/v1/tenancies/" + d.tenancyId() + "/agreement/questions").header("Authorization", d.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"What is the notice period?\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.engine").value("rules"));
        verify(chatModel, never()).complete(any(), any());
    }

    @Test
    void endingOrExpiryDeletesEverythingAndNothingElse() throws Exception {
        // Other tests' sandboxes share this database: clear them first so counts compare exactly.
        jdbc.queryForList("SELECT id FROM demo_sandboxes", UUID.class).forEach(purge::purge);
        TestUser real = newUser("Meera Nair");
        String realTenancy = createTenancy(real);
        Map<String, Long> before = tableCounts();

        Demo first = start("LANDLORD");
        List<String> files = jdbc.queryForList("""
                SELECT p.storage_key FROM inspection_photos p JOIN inspection_items i ON i.id = p.inspection_item_id
                JOIN inspections n ON n.id = i.inspection_id WHERE n.tenancy_id = ?::uuid""", String.class, first.tenancyId());
        assertThat(files).hasSize(6);
        assertThat(storage.open(files.getFirst())).isNotNull();
        mvc.perform(delete("/api/v1/demo").header("Authorization", first.bearer()))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", Matchers.containsString("Max-Age=0")));
        assertThat(tableCounts()).isEqualTo(before);
        assertThatThrownBy(() -> storage.open(files.getFirst())).isInstanceOf(RuntimeException.class);
        mvc.perform(get("/api/v1/me").header("Authorization", first.bearer())).andExpect(status().isUnauthorized());

        // Expiry: the session stops working at once, and the purge removes the rest.
        Demo second = start("TENANT");
        clock.advance(Duration.ofHours(2).plusMinutes(1));
        suspended.reload();
        mvc.perform(get("/api/v1/tenancies").header("Authorization", second.bearer())).andExpect(status().isUnauthorized());
        assertThat(demo.purgeExpired()).isEqualTo(1);
        assertThat(tableCounts()).isEqualTo(before);
        // The real tenancy is untouched.
        mvc.perform(get("/api/v1/tenancies/" + realTenancy).header("Authorization", real.bearer())).andExpect(status().isOk());
    }

    @Test
    void evenThePurgeCannotDeleteRealEvidence() throws Exception {
        TestUser real = newUser("Meera Nair");
        String realTenancy = createTenancy(real);
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            jdbc.queryForObject("SELECT set_config('rentora.sandbox_purge', 'on', true)", String.class);
            jdbc.update("DELETE FROM audit_events WHERE tenancy_id = ?::uuid", realTenancy);
        })).hasMessageContaining("append-only");
        assertThat(count("SELECT count(*) FROM audit_events WHERE tenancy_id = ?::uuid", realTenancy)).isPositive();
    }

    @Test
    void startsAreLimitedPerAddress() throws Exception {
        for (int i = 0; i < 5; i++) {
            start(i % 2 == 0 ? "TENANT" : "LANDLORD");
        }
        mvc.perform(post("/api/v1/demo").header("X-Rentora-Client", "web").contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"TENANT\"}")).andExpect(status().isTooManyRequests());
    }

    // ---- helpers ----

    private Demo start(String role) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/demo").header("X-Rentora-Client", "web")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"" + role + "\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", Matchers.containsString("HttpOnly")))
                .andReturn();
        String token = JsonPath.read(json(result), "$.accessToken");
        String email = JsonPath.read(json(result), "$.user.email");
        String tenancy = JsonPath.read(json(mvc.perform(get("/api/v1/tenancies").header("Authorization", "Bearer " + token))
                .andReturn()), "$[0].id");
        return new Demo(token, email, tenancy);
    }

    private String createTenancy(TestUser user) throws Exception {
        return JsonPath.read(json(mvc.perform(post("/api/v1/tenancies")
                        .header("Authorization", user.bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"myRole":"TENANT","layout":"BHK_1",
                                 "property":{"nickname":"Koramangala 1BHK","addressLine1":"12, 4th Cross",
                                   "city":"Bengaluru","state":"Karnataka","pincode":"560034","propertyType":"APARTMENT"},
                                 "terms":{"monthlyRentPaise":1800000,"securityDepositPaise":5400000,"rentDueDay":1,
                                   "startDate":"2027-02-01","noticePeriodDays":30}}
                                """))
                .andExpect(status().isCreated()).andReturn()), "$.id");
    }

    /** Row counts of every application table: what a purge must restore exactly. */
    private Map<String, Long> tableCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String table : jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_type = 'BASE TABLE' AND table_name <> 'flyway_schema_history'
                ORDER BY table_name""", String.class)) {
            counts.put(table, count("SELECT count(*) FROM " + table));
        }
        return counts;
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
