package com.rentora.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.support.IntegrationTest;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** M2 acceptance: tenancies, rooms, invites, two-party confirmation, access control and the audit log. */
class TenancyFlowIT extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void creatingATenancyBuildsRoomsFromTheLayoutAndAuditsIt() throws Exception {
        TestUser asha = newUser("Asha Rao");

        MvcResult created = mvc.perform(post("/api/v1/tenancies")
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("TENANT", "BHK_2", 2_500_000)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.myRole").value("TENANT"))
                .andExpect(jsonPath("$.termsVersion").value(1))
                .andExpect(jsonPath("$.iHaveConfirmed").value(true))
                .andExpect(jsonPath("$.terms.monthlyRentPaise").value(2_500_000))
                .andExpect(jsonPath("$.members.length()").value(1))
                .andReturn();

        List<String> roomNames = JsonPath.read(json(created), "$.rooms[*].name");
        assertThat(roomNames).contains("Entrance, meters and keys", "Living room", "Kitchen", "Bedroom 1",
                "Bedroom 2", "Bathroom 1", "Bathroom 2", "Balcony");
        List<String> kitchenItems = JsonPath.read(json(created), "$.rooms[?(@.name == 'Kitchen')].items[*].name");
        assertThat(kitchenItems).contains("Chimney or exhaust fan");

        String id = JsonPath.read(json(created), "$.id");
        mvc.perform(get("/api/v1/tenancies/" + id + "/activity").header("Authorization", asha.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("TENANCY_CREATED"))
                .andExpect(jsonPath("$[0].actorName").value("Asha Rao"));

        mvc.perform(get("/api/v1/tenancies").header("Authorization", asha.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].needsMyConfirmation").value(false));
    }

    @Test
    void inviteAcceptAndConfirmActivatesTheTenancyAndLocksIt() throws Exception {
        TestUser asha = newUser("Asha Rao");
        TestUser ravi = newUser("Ravi Kumar");
        String id = createTenancy(asha, "TENANT");

        String token = invite(asha, id, "LANDLORD", ravi.email());

        // Anyone holding the link can preview it without logging in.
        mvc.perform(get("/api/v1/invites/" + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("LANDLORD"))
                .andExpect(jsonPath("$.invitedBy").value("Asha Rao"))
                .andExpect(jsonPath("$.restrictedToEmail").value(true));

        mvc.perform(post("/api/v1/invites/" + token + "/accept").header("Authorization", ravi.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenancyId").value(id));

        mvc.perform(get("/api/v1/tenancies/" + id).header("Authorization", ravi.bearer()))
                .andExpect(jsonPath("$.status").value("PENDING_CONFIRMATION"))
                .andExpect(jsonPath("$.myRole").value("LANDLORD"))
                .andExpect(jsonPath("$.iHaveConfirmed").value(false));

        confirm(ravi, id, 1).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));

        // Locked: neither side can change terms once both confirmed.
        mvc.perform(put("/api/v1/tenancies/" + id + "/terms")
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(termsBody(3_000_000)))
                .andExpect(status().isConflict());

        // The link was single-use.
        mvc.perform(get("/api/v1/invites/" + token)).andExpect(status().isNotFound());

        List<String> actions = JsonPath.read(json(mvc.perform(get("/api/v1/tenancies/" + id + "/activity")
                .header("Authorization", asha.bearer())).andReturn()), "$[*].action");
        assertThat(actions).contains("TENANCY_CREATED", "INVITE_CREATED", "MEMBER_JOINED", "TERMS_CONFIRMED", "TENANCY_ACTIVATED");
    }

    @Test
    void changingTermsRequiresEveryoneElseToConfirmTheNewVersion() throws Exception {
        TestUser asha = newUser("Asha Rao");
        TestUser ravi = newUser("Ravi Kumar");
        String id = createTenancy(asha, "TENANT");
        join(ravi, invite(asha, id, "LANDLORD", null));

        mvc.perform(put("/api/v1/tenancies/" + id + "/terms")
                        .header("Authorization", ravi.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(termsBody(2_700_000)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.termsVersion").value(2))
                .andExpect(jsonPath("$.iHaveConfirmed").value(true))
                .andExpect(jsonPath("$.status").value("PENDING_CONFIRMATION"));

        // Asha confirming the old version she saw earlier must fail.
        confirm(asha, id, 1).andExpect(status().isConflict());
        confirm(asha, id, 2).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));

        mvc.perform(get("/api/v1/tenancies/" + id + "/activity").header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$[?(@.action == 'TERMS_CHANGED')].summary")
                        .value(Matchers.hasItem(Matchers.containsString("₹25,000 → ₹27,000"))));
    }

    @Test
    void outsidersGetNotFoundForEverything() throws Exception {
        TestUser asha = newUser("Asha Rao");
        TestUser mallory = newUser("Mallory");
        String id = createTenancy(asha, "TENANT");
        String roomId = JsonPath.read(json(mvc.perform(get("/api/v1/tenancies/" + id)
                .header("Authorization", asha.bearer())).andReturn()), "$.rooms[0].id");

        mvc.perform(get("/api/v1/tenancies/" + id).header("Authorization", mallory.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/tenancies/" + id + "/activity").header("Authorization", mallory.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/tenancies/" + id + "/terms")
                        .header("Authorization", mallory.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(termsBody(100)))
                .andExpect(status().isNotFound());
        confirm(mallory, id, 1).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/tenancies/" + id + "/rooms/" + roomId).header("Authorization", mallory.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/tenancies/" + id + "/invites")
                        .header("Authorization", mallory.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"TENANT\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/tenancies").header("Authorization", mallory.bearer()))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/tenancies/" + UUID.randomUUID()).header("Authorization", asha.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void emailRestrictedInviteOnlyWorksForThatEmail() throws Exception {
        TestUser asha = newUser("Asha Rao");
        TestUser mallory = newUser("Mallory");
        String id = createTenancy(asha, "TENANT");
        String token = invite(asha, id, "LANDLORD", "ravi.kumar@example.com");

        mvc.perform(post("/api/v1/invites/" + token + "/accept").header("Authorization", mallory.bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("ra•••")));

        TestUser ravi = login("Ravi.Kumar@example.com");
        join(ravi, token);
    }

    @Test
    void aTenancyHasAtMostOneLandlord() throws Exception {
        TestUser ravi = newUser("Ravi Kumar");
        String id = createTenancy(ravi, "LANDLORD");

        mvc.perform(post("/api/v1/tenancies/" + id + "/invites")
                        .header("Authorization", ravi.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"LANDLORD\"}"))
                .andExpect(status().isConflict());

        // Flatmates: several tenants are fine.
        join(newUser("Asha Rao"), invite(ravi, id, "TENANT", null));
        join(newUser("Meera Iyer"), invite(ravi, id, "TENANT", null));
        mvc.perform(get("/api/v1/tenancies/" + id).header("Authorization", ravi.bearer()))
                .andExpect(jsonPath("$.members.length()").value(3));
    }

    @Test
    void invalidInputReturnsAnErrorPerField() throws Exception {
        TestUser asha = newUser("Asha Rao");
        String body = createBody("TENANT", "BHK_1", 2_500_000).replace("\"560038\"", "\"12\"")
                .replace("\"rentDueDay\":5", "\"rentDueDay\":31");

        mvc.perform(post("/api/v1/tenancies")
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['property.pincode']").value("must be a 6-digit PIN code"))
                .andExpect(jsonPath("$.errors['terms.rentDueDay']").exists());
    }

    @Test
    void membersCanEditRoomsAndItems() throws Exception {
        TestUser asha = newUser("Asha Rao");
        String id = createTenancy(asha, "TENANT");
        String rooms = "/api/v1/tenancies/" + id + "/rooms";

        MvcResult study = mvc.perform(post(rooms)
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Study\",\"roomType\":\"STUDY\",\"withDefaultItems\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items.length()").value(4))
                .andReturn();
        String roomId = JsonPath.read(json(study), "$.id");

        mvc.perform(patch(rooms + "/" + roomId)
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Home office\"}"))
                .andExpect(jsonPath("$.name").value("Home office"));

        MvcResult withDesk = mvc.perform(post(rooms + "/" + roomId + "/items")
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Desk\",\"category\":\"FURNITURE\",\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items.length()").value(5))
                .andReturn();
        String deskId = JsonPath.read(json(withDesk), "$.items[4].id");

        mvc.perform(put(rooms + "/" + roomId + "/items/" + deskId)
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Desk and chair\",\"category\":\"FURNITURE\",\"quantity\":2}"))
                .andExpect(jsonPath("$.items[4].quantity").value(2));

        mvc.perform(delete(rooms + "/" + roomId + "/items/" + deskId).header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.items.length()").value(4));
        mvc.perform(delete(rooms + "/" + roomId).header("Authorization", asha.bearer()))
                .andExpect(status().isNoContent());
        mvc.perform(delete(rooms + "/" + roomId).header("Authorization", asha.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void cancelledTenanciesInvalidateTheirInvites() throws Exception {
        TestUser asha = newUser("Asha Rao");
        String id = createTenancy(asha, "TENANT");
        String token = invite(asha, id, "LANDLORD", null);

        mvc.perform(post("/api/v1/tenancies/" + id + "/cancel").header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mvc.perform(get("/api/v1/invites/" + token)).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/invites/" + token + "/accept").header("Authorization", newUser("Ravi").bearer()))
                .andExpect(status().isConflict());
    }

    @Test
    void revokedInvitesStopWorking() throws Exception {
        TestUser asha = newUser("Asha Rao");
        String id = createTenancy(asha, "TENANT");
        MvcResult created = mvc.perform(post("/api/v1/tenancies/" + id + "/invites")
                        .header("Authorization", asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"LANDLORD\"}"))
                .andReturn();
        String inviteId = JsonPath.read(json(created), "$.id");
        String token = JsonPath.read(json(created), "$.token");

        mvc.perform(delete("/api/v1/tenancies/" + id + "/invites/" + inviteId).header("Authorization", asha.bearer()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/invites/" + token)).andExpect(status().isNotFound());
    }

    @Test
    void auditLogCannotBeRewritten() {
        assertThatThrownBy(() -> jdbc.update("update audit_events set summary = 'tampered'"))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("delete from audit_events"))
                .hasMessageContaining("append-only");
    }

    // ---- helpers ----

    private String createTenancy(TestUser user, String role) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/tenancies")
                        .header("Authorization", user.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(role, "BHK_1", 2_500_000)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(json(result), "$.id");
    }

    /** Creates an invite and returns the raw token, taken from the email when one is sent. */
    private String invite(TestUser from, String tenancyId, String role, String email) throws Exception {
        String body = email == null
                ? "{\"role\":\"" + role + "\"}"
                : "{\"role\":\"" + role + "\",\"email\":\"" + email + "\"}";
        MvcResult result = mvc.perform(post("/api/v1/tenancies/" + tenancyId + "/invites")
                        .header("Authorization", from.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        String token = JsonPath.read(json(result), "$.token");
        if (email != null) {
            ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
            verify(inviteMailer).sendInvite(eq(email.toLowerCase()), anyString(), anyString(), any(), link.capture());
            assertThat(link.getValue()).isEqualTo("http://localhost:3000/invite/" + token);
        }
        return token;
    }

    private void join(TestUser user, String token) throws Exception {
        mvc.perform(post("/api/v1/invites/" + token + "/accept").header("Authorization", user.bearer()))
                .andExpect(status().isOk());
    }

    private ResultActions confirm(TestUser user, String id, int version)
            throws Exception {
        return mvc.perform(post("/api/v1/tenancies/" + id + "/confirm")
                .header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"termsVersion\":" + version + "}"));
    }

    private static String createBody(String role, String layout, long rentPaise) {
        return """
                {
                  "myRole": "%s",
                  "layout": "%s",
                  "property": {
                    "nickname": "Indiranagar 2BHK",
                    "addressLine1": "Flat 302, Lake View Apartments",
                    "addressLine2": "12th Main Road",
                    "locality": "Indiranagar",
                    "city": "Bengaluru",
                    "state": "Karnataka",
                    "pincode": "560038",
                    "propertyType": "APARTMENT"
                  },
                  "terms": %s
                }
                """.formatted(role, layout, termsBody(rentPaise));
    }

    private static String termsBody(long rentPaise) {
        return """
                {"monthlyRentPaise":%d,"securityDepositPaise":10000000,"rentDueDay":5,
                 "startDate":"2027-01-01","endDate":"2027-12-31","noticePeriodDays":60}
                """.formatted(rentPaise);
    }
}
