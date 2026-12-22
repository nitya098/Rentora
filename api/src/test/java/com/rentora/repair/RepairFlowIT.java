package com.rentora.repair;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.inspection.TestImages;
import com.rentora.support.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** M6 acceptance: repair tickets from report to confirmed fix, with photos, reminders and auto-close. */
class RepairFlowIT extends IntegrationTest {

    @Autowired
    private RepairService service;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aRepairGoesFromReportToConfirmedFix() throws Exception {
        Scenario s = activeTenancy();
        MvcResult raised = raise(s.asha, s, "Kitchen tap leaking", "URGENT", "Kitchen").andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary.number").value(1))
                .andExpect(jsonPath("$.summary.status").value("OPEN"))
                .andExpect(jsonPath("$.summary.roomName").value("Kitchen"))
                .andExpect(jsonPath("$.events[0].kind").value("RAISED"))
                .andExpect(jsonPath("$.actions.acknowledge").value(false))
                .andExpect(jsonPath("$.actions.cancel").value(true))
                .andReturn();
        String ticket = JsonPath.read(json(raised), "$.summary.id");
        verify(repairMailer).update(eq(s.ravi.email()), eq("Ravi Kumar"), eq("Koramangala 1BHK"),
                eq("Asha Rao reported a repair: #1 Kitchen tap leaking"), anyString(), contains("/repairs/" + ticket));
        raise(s.asha, s, "Fan", "LOW", "Attic").andExpect(status().isBadRequest()); // not a room of this property

        // A photo, served back through a signed link.
        MvcResult withPhoto = mvc.perform(multipart(url(s, ticket) + "/photos")
                        .file(new MockMultipartFile("file", "tap.jpg", "image/jpeg", TestImages.jpeg(80, 60)))
                        .header("Authorization", s.asha.bearer()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.events[1].kind").value("PHOTO"))
                .andExpect(jsonPath("$.summary.photos").value(1))
                .andReturn();
        String photoUrl = JsonPath.read(json(withPhoto), "$.events[1].photos[0].url");
        mvc.perform(get(photoUrl)).andExpect(status().isOk());
        mvc.perform(multipart(url(s, ticket) + "/photos")
                        .file(new MockMultipartFile("file", "x.jpg", "image/jpeg", "not an image".getBytes()))
                        .header("Authorization", s.asha.bearer()))
                .andExpect(status().isUnsupportedMediaType());

        act(s.asha, s, ticket, "acknowledge", null).andExpect(status().isForbidden());
        act(s.ravi, s, ticket, "acknowledge", "Plumber coming Saturday").andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status").value("ACKNOWLEDGED"))
                .andExpect(jsonPath("$.actions.start").value(true));
        mvc.perform(post(url(s, ticket) + "/comments").header("Authorization", s.asha.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"Thanks, I'll be home\"}"))
                .andExpect(jsonPath("$.events[3].message").value("Thanks, I'll be home"));
        act(s.ravi, s, ticket, "start", null).andExpect(jsonPath("$.summary.status").value("IN_PROGRESS"));
        act(s.asha, s, ticket, "cancel", null).andExpect(status().isConflict()); // work has started

        resolve(s.ravi, s, ticket, "{\"message\":\"Washer replaced\",\"costPaise\":45000}").andExpect(status().isBadRequest());
        resolve(s.ravi, s, ticket, "{\"message\":\"Washer replaced\",\"costPaise\":45000,\"costBorneBy\":\"LANDLORD\"}")
                .andExpect(jsonPath("$.summary.status").value("RESOLVED"))
                .andExpect(jsonPath("$.costPaise").value(45000))
                .andExpect(jsonPath("$.events[-1].message").value("Washer replaced\nCost ₹450, paid by landlord."));

        act(s.asha, s, ticket, "reopen", "").andExpect(status().isBadRequest());
        act(s.asha, s, ticket, "reopen", "Still dripping at night").andExpect(jsonPath("$.summary.status").value("OPEN"));
        verify(repairMailer).update(eq(s.ravi.email()), any(), any(), eq("Asha Rao says #1 Kitchen tap leaking isn't fixed"),
                eq("Still dripping at night"), any());
        resolve(s.ravi, s, ticket, "{\"message\":\"Tap replaced\"}").andExpect(jsonPath("$.summary.status").value("RESOLVED"));
        act(s.ravi, s, ticket, "close", null).andExpect(status().isForbidden());
        act(s.asha, s, ticket, "close", "All good").andExpect(jsonPath("$.summary.status").value("CLOSED"))
                .andExpect(jsonPath("$.actions.comment").value(false));
        mvc.perform(post(url(s, ticket) + "/comments").header("Authorization", s.asha.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"one more\"}")).andExpect(status().isConflict());

        // The history can't be rewritten.
        assertThatThrownBy(() -> jdbc.update("update repair_events set message = 'edited'")).hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("delete from repair_photos")).hasMessageContaining("append-only");

        List<String> actions = JsonPath.read(json(mvc.perform(get("/api/v1/tenancies/" + s.tenancy + "/activity")
                .header("Authorization", s.asha.bearer())).andReturn()), "$[*].action");
        assertThat(actions).contains("REPAIR_RAISED", "REPAIR_RESOLVED", "REPAIR_REOPENED", "REPAIR_CLOSED");
    }

    @Test
    void listsOpenTicketsFirstAndOnlyTheReporterCanCancel() throws Exception {
        Scenario s = activeTenancy();
        String low = id(raise(s.asha, s, "Loose cupboard hinge", "LOW", null));
        String urgent = id(raise(s.asha, s, "No water", "URGENT", "Kitchen"));
        String byLandlord = id(raise(s.ravi, s, "Pest control visit", "NORMAL", null));

        act(s.asha, s, byLandlord, "cancel", null).andExpect(status().isForbidden());
        act(s.ravi, s, byLandlord, "cancel", "Rescheduled").andExpect(jsonPath("$.summary.status").value("CANCELLED"));

        mvc.perform(get("/api/v1/tenancies/" + s.tenancy + "/repairs").header("Authorization", s.ravi.bearer()))
                .andExpect(jsonPath("$.open").value(2))
                .andExpect(jsonPath("$.tickets[0].id").value(urgent))
                .andExpect(jsonPath("$.tickets[1].id").value(low))
                .andExpect(jsonPath("$.tickets[2].status").value("CANCELLED"))
                .andExpect(jsonPath("$.tickets[0].title").value("No water"))
                .andExpect(jsonPath("$.rooms").isArray());

        TestUser stranger = newUser("Stranger");
        mvc.perform(get("/api/v1/tenancies/" + s.tenancy + "/repairs/" + urgent).header("Authorization", stranger.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void landlordsAreRemindedOnceAndFixedTicketsCloseThemselves() throws Exception {
        Scenario s = activeTenancy();
        Instant start = Instant.parse("2027-03-01T06:30:00Z");
        clock.setTo(start);
        String urgent = id(raise(s.asha, s, "Power cut in bedroom", "URGENT", null));
        String normal = id(raise(s.asha, s, "Door handle loose", "NORMAL", null));

        clock.setTo(start.plus(Duration.ofHours(25)));
        mvc.perform(get(url(s, urgent)).header("Authorization", s.asha.bearer())).andExpect(jsonPath("$.summary.overdue").value(true));
        service.notifyOverdue();
        service.notifyOverdue();
        verify(repairMailer, times(1)).overdue(eq(s.ravi.email()), eq("Ravi Kumar"), any(), eq("#1 Power cut in bedroom"),
                eq("25 hours ago"), any());
        verify(repairMailer, never()).overdue(any(), any(), any(), eq("#2 Door handle loose"), any(), any());

        resolve(s.ravi, s, normal, "{}").andExpect(jsonPath("$.summary.status").value("RESOLVED"));
        clock.setTo(start.plus(Duration.ofDays(9)));
        assertThat(service.autoClose(RepairJobs.AUTO_CLOSE_AFTER)).isPositive();
        mvc.perform(get(url(s, normal)).header("Authorization", s.asha.bearer()))
                .andExpect(jsonPath("$.summary.status").value("CLOSED"))
                .andExpect(jsonPath("$.events[-1].kind").value("AUTO_CLOSED"))
                .andExpect(jsonPath("$.events[-1].actorName").value("Rentora"));
        mvc.perform(get(url(s, urgent)).header("Authorization", s.asha.bearer()))
                .andExpect(jsonPath("$.summary.status").value("OPEN"));
    }

    @Test
    void repairsNeedAnActiveTenancy() throws Exception {
        TestUser solo = newUser("Solo Tenant");
        String draft = createTenancy(solo);
        mvc.perform(post("/api/v1/tenancies/" + draft + "/repairs").header("Authorization", solo.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"description\":\"y\",\"category\":\"OTHER\",\"urgency\":\"LOW\"}"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/v1/tenancies/" + draft + "/repairs").header("Authorization", solo.bearer()))
                .andExpect(jsonPath("$.canRaise").value(false));
    }

    // ---- helpers ----

    private record Scenario(TestUser asha, TestUser ravi, String tenancy) {}

    private Scenario activeTenancy() throws Exception {
        TestUser asha = newUser("Asha Rao");
        TestUser ravi = newUser("Ravi Kumar");
        String tenancy = createTenancy(asha);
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

    private String createTenancy(TestUser tenant) throws Exception {
        return JsonPath.read(json(mvc.perform(post("/api/v1/tenancies")
                        .header("Authorization", tenant.bearer())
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
    }

    private static String url(Scenario s, String ticket) {
        return "/api/v1/tenancies/" + s.tenancy + "/repairs/" + ticket;
    }

    private ResultActions raise(TestUser user, Scenario s, String title, String urgency, String room) throws Exception {
        return mvc.perform(post("/api/v1/tenancies/" + s.tenancy + "/repairs").header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"%s\",\"description\":\"%s, please fix\",\"category\":\"PLUMBING\",\"urgency\":\"%s\"%s}"
                        .formatted(title, title, urgency, room == null ? "" : ",\"roomName\":\"" + room + "\"")));
    }

    private String id(ResultActions raised) throws Exception {
        return JsonPath.read(json(raised.andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary.id").value(matchesPattern("[0-9a-f-]{36}"))).andReturn()), "$.summary.id");
    }

    private ResultActions act(TestUser user, Scenario s, String ticket, String action, String message) throws Exception {
        return mvc.perform(post(url(s, ticket) + "/" + action).header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(message == null ? "{}" : "{\"message\":\"" + message + "\"}"));
    }

    private ResultActions resolve(TestUser user, Scenario s, String ticket, String body) throws Exception {
        return mvc.perform(post(url(s, ticket) + "/resolve").header("Authorization", user.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
