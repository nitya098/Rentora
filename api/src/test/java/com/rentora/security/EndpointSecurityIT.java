package com.rentora.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Walks every API endpoint the application actually registers, so a new endpoint can't ship without access
 * control: anonymous callers get 401 everywhere except the deliberately public endpoints, and a signed-in user
 * who isn't a member of a tenancy can't reach anything in it (404, so its existence isn't revealed).
 */
public class EndpointSecurityIT extends IntegrationTest {

    /** Public on purpose; each is authenticated another way (see SecurityConfig). */
    public static final Set<String> PUBLIC = Set.of(
            "POST /api/v1/auth/otp/request", "POST /api/v1/auth/otp/verify", "POST /api/v1/auth/refresh", "POST /api/v1/auth/logout",
            "GET /api/v1/meta", "GET /api/v1/invites/{token}", "POST /api/v1/webhooks/razorpay", "GET /api/v1/photos/{photoId}", "GET /api/v1/verify/{code}");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mappings;

    record Endpoint(HttpMethod method, String pattern) {
        String key() {
            return method.name() + " " + pattern;
        }
    }

    private List<Endpoint> endpoints() {
        List<Endpoint> out = new ArrayList<>();
        mappings.getHandlerMethods().forEach((info, handler) -> {
            if (handler.getBeanType().getPackageName().startsWith("org.springdoc")) {
                return; // the API reference: public by design, checked in OpenApiContractIT
            }
            for (String pattern : info.getPatternValues()) {
                if (!pattern.startsWith("/api/")) {
                    continue;
                }
                Set<RequestMethod> methods = info.getMethodsCondition().getMethods();
                for (RequestMethod m : methods.isEmpty() ? Set.of(RequestMethod.GET) : methods) {
                    out.add(new Endpoint(HttpMethod.valueOf(m.name()), pattern));
                }
            }
        });
        return out;
    }

    @Test
    void theInventoryCoversTheWholeApi() {
        List<Endpoint> all = endpoints();
        assertThat(all).hasSizeGreaterThan(80);
        assertThat(all).extracting(Endpoint::pattern).contains("/api/v1/tenancies/{tenancyId}/agreement", "/api/v1/admin/overview");
    }

    @Test
    void anonymousCallersAreRefusedEverywhereButThePublicEndpoints() throws Exception {
        List<String> leaks = new ArrayList<>();
        for (Endpoint e : endpoints()) {
            if (PUBLIC.contains(e.key())) {
                continue;
            }
            int status = mvc.perform(build(e, fill(e.pattern(), UUID.randomUUID().toString()))).andReturn().getResponse().getStatus();
            if (status != 401) {
                leaks.add(e.key() + " -> " + status);
            }
        }
        assertThat(leaks).as("endpoints reachable without a token").isEmpty();
    }

    @Test
    void outsidersCantReachAnyTenancyOrAdminEndpoint() throws Exception {
        TestUser owner = newUser("Owner");
        TestUser outsider = newUser("Outsider");
        String tenancy = JsonPath.read(json(mvc.perform(post("/api/v1/tenancies").header("Authorization", owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"myRole":"TENANT","layout":"RK_1",
                         "property":{"nickname":"Probe","addressLine1":"1 Main Rd","city":"Bengaluru","state":"Karnataka",
                           "pincode":"560001","propertyType":"APARTMENT"},
                         "terms":{"monthlyRentPaise":1000000,"securityDepositPaise":3000000,"rentDueDay":5,
                           "startDate":"2027-01-01","noticePeriodDays":30}}"""))
                .andExpect(status().isCreated()).andReturn()), "$.id");

        List<String> leaks = new ArrayList<>();
        int checked = 0;
        for (Endpoint e : endpoints()) {
            boolean tenancyScoped = e.pattern().startsWith("/api/v1/tenancies/{tenancyId}");
            boolean admin = e.pattern().startsWith("/api/v1/admin");
            if (!tenancyScoped && !admin) {
                continue;
            }
            checked++;
            int status = mvc.perform(build(e, fill(e.pattern(), tenancy)).header("Authorization", outsider.bearer()))
                    .andReturn().getResponse().getStatus();
            // 404 is the answer; 400/405/415 mean the request was refused before reaching any data.
            boolean ok = status == 404 || (tenancyScoped && (status == 400 || status == 405 || status == 415));
            if (!ok) {
                leaks.add(e.key() + " -> " + status);
            }
        }
        assertThat(checked).isGreaterThan(70);
        assertThat(leaks).as("tenancy or admin endpoints an outsider could reach").isEmpty();
    }

    @Test
    void responsesCarrySecurityHeaders() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/meta"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'; sandbox"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("X-Frame-Options", "DENY"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Referrer-Policy", "no-referrer"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("https://api.rentora.test/api/v1/meta"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/meta"))
                .andExpect(jsonPath("$.name").exists());
    }

    // ---- helpers ----

    private static final Pattern VARIABLE = Pattern.compile("\\{([^}/]+)}");

    /** Puts the tenancy into {tenancyId} and random IDs everywhere else. */
    static String fill(String pattern, String tenancyId) {
        Matcher m = VARIABLE.matcher(pattern);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String name = m.group(1);
            m.appendReplacement(out, name.equals("tenancyId") ? tenancyId : UUID.randomUUID().toString());
        }
        m.appendTail(out);
        return out.toString();
    }

    private static MockHttpServletRequestBuilder build(Endpoint e, String path) {
        MockHttpServletRequestBuilder b = request(e.method(), path);
        if (e.method() == HttpMethod.POST || e.method() == HttpMethod.PUT || e.method() == HttpMethod.PATCH) {
            b.contentType(MediaType.APPLICATION_JSON).content("{}");
        }
        return b;
    }
}
