package com.rentora.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.invocation.Invocation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** M9: administrators see counts and system state, and can suspend accounts; nobody else can tell the panel exists. */
class AdminFlowIT extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void administratorsSeeTheOverviewAndOthersSeeNothing() throws Exception {
        TestUser admin = login(ADMIN_EMAIL);
        TestUser user = newUser("Asha Rao");

        mvc.perform(get("/api/v1/me").header("Authorization", admin.bearer())).andExpect(jsonPath("$.admin").value(true));
        mvc.perform(get("/api/v1/me").header("Authorization", user.bearer())).andExpect(jsonPath("$.admin").value(false));
        for (String path : new String[] {"/overview", "/system", "/users", "/actions"}) {
            mvc.perform(get("/api/v1/admin" + path).header("Authorization", user.bearer())).andExpect(status().isNotFound());
        }

        mvc.perform(get("/api/v1/admin/overview").header("Authorization", admin.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.users.total").value(greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.users.newLast30Days").value(greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.signups.length()").value(14))
                .andExpect(jsonPath("$.payments.openOrders").isNumber())
                .andExpect(jsonPath("$.agreements.documents").isNumber());
        mvc.perform(get("/api/v1/admin/system").header("Authorization", admin.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.database.up").value(true))
                .andExpect(jsonPath("$.redis.up").value(true))
                .andExpect(jsonPath("$.schemaVersion").value(latestMigration()))
                // The build's version, as /api/v1/meta reports it (it was once a hard-coded fallback).
                .andExpect(jsonPath("$.version").value(Matchers.matchesPattern("\\d+\\.\\d+\\.\\d+")))
                .andExpect(jsonPath("$.metricsEnabled").value(true))
                .andExpect(jsonPath("$.ai").value("Built-in reader only"))
                .andExpect(jsonPath("$.outbox.dead").isNumber());
        // Search is by email or name, and wildcards in the query are taken literally.
        mvc.perform(get("/api/v1/admin/users").param("query", user.email()).header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.users[0].displayName").value("Asha Rao"))
                .andExpect(jsonPath("$.users[0].suspendedAt").doesNotExist());
        mvc.perform(get("/api/v1/admin/users").param("query", "%").header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/v1/admin/users").param("size", "1000").header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$.size").value(AdminService.MAX_PAGE_SIZE));
    }

    @Test
    void suspensionEndsEverySessionAndBlocksLoginUntilRestored() throws Exception {
        TestUser admin = login(ADMIN_EMAIL);
        String email = "suspend-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted());
        MvcResult session = mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"code\":\"" + lastCodeSentTo(email) + "\"}")).andReturn();
        String token = JsonPath.read(json(session), "$.accessToken");
        String id = JsonPath.read(json(session), "$.user.id");
        Cookie refresh = session.getResponse().getCookie("rentora_refresh");

        // Administrators can't be suspended from the panel, and reasons are required.
        String adminId = JsonPath.read(json(mvc.perform(get("/api/v1/me").header("Authorization", admin.bearer())).andReturn()), "$.id");
        suspend(admin, adminId, "test").andExpect(status().isConflict());
        suspend(admin, id, " ").andExpect(status().isBadRequest());
        // Only administrators can suspend.
        mvc.perform(post("/api/v1/admin/users/" + adminId + "/suspend").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"revenge\"}")).andExpect(status().isNotFound());

        suspend(admin, id, "Reported for spam invites").andExpect(status().isOk())
                .andExpect(jsonPath("$.suspendedReason").value("Reported for spam invites"));
        suspend(admin, id, "again").andExpect(status().isConflict());

        // The existing access token, the refresh cookie and new logins all stop working.
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/refresh").cookie(refresh).header("X-Rentora-Client", "web")).andExpect(status().isUnauthorized());
        int sent = mockingDetails().size();
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted());
        assertThat(mockingDetails().size()).as("no code is emailed to a suspended account").isEqualTo(sent);

        mvc.perform(post("/api/v1/admin/users/" + id + "/restore").header("Authorization", admin.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.suspendedAt").doesNotExist());
        TestUser back = login(email);
        mvc.perform(get("/api/v1/me").header("Authorization", back.bearer())).andExpect(status().isOk());

        mvc.perform(get("/api/v1/admin/actions").header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$[0].action").value("USER_RESTORED"))
                .andExpect(jsonPath("$[1].action").value("USER_SUSPENDED"))
                .andExpect(jsonPath("$[1].detail").value(containsString("1 session(s) ended")))
                .andExpect(jsonPath("$[*].target").value(hasItem(email)));
        // The log can't be edited, even directly in the database.
        Assertions.assertThatThrownBy(() -> jdbc.update("DELETE FROM admin_actions"))
                .hasMessageContaining("append-only");
    }

    private ResultActions suspend(TestUser admin, String id, String reason) throws Exception {
        return mvc.perform(post("/api/v1/admin/users/" + id + "/suspend").header("Authorization", admin.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"" + reason + "\"}"));
    }

    private List<Invocation> mockingDetails() {
        return new ArrayList<>(Mockito.mockingDetails(loginCodeMailer).getInvocations());
    }


    /** The highest V<n>__ migration on the classpath, so adding a migration doesn't break this test. */
    private static String latestMigration() throws IOException {
        int latest = 0;
        for (Resource r : new PathMatchingResourcePatternResolver().getResources("classpath:db/migration/V*__*.sql")) {
            String name = r.getFilename();
            latest = Math.max(latest, Integer.parseInt(name.substring(1, name.indexOf("__"))));
        }
        return Integer.toString(latest);
    }
}
