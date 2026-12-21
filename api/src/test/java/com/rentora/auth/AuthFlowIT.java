package com.rentora.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

/** End-to-end auth flows against real Postgres and Redis. Emails are captured instead of sent. */
class AuthFlowIT extends IntegrationTest {

    private static final String COOKIE = "rentora_refresh";

    @Test
    void firstLoginCreatesAccountAndTokenAccessesProfile() throws Exception {
        String email = uniqueEmail();

        MvcResult first = loginResult(email);
        assertThat(JsonPath.<Boolean>read(body(first), "$.isNewUser")).isTrue();
        Cookie cookie = first.getResponse().getCookie(COOKIE);
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getPath()).isEqualTo("/api/v1/auth");

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + accessToken(first)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));

        MvcResult second = loginResult(email.toUpperCase());
        assertThat(JsonPath.<Boolean>read(body(second), "$.isNewUser")).isFalse();
    }

    @Test
    void unknownAndKnownEmailsGetTheSameResponse() throws Exception {
        String known = uniqueEmail();
        loginResult(known);

        mvc.perform(requestCode(known)).andExpect(status().isAccepted());
        mvc.perform(requestCode(uniqueEmail())).andExpect(status().isAccepted());
    }

    @Test
    void codeStopsWorkingAfterFiveWrongGuesses() throws Exception {
        String email = uniqueEmail();
        mvc.perform(requestCode(email)).andExpect(status().isAccepted());
        String code = lastCodeSentTo(email);
        String wrong = code.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 5; i++) {
            mvc.perform(verifyCode(email, wrong)).andExpect(status().isUnauthorized());
        }
        mvc.perform(verifyCode(email, code)).andExpect(status().isUnauthorized());
    }

    @Test
    void requestingANewCodeCancelsTheOldOne() throws Exception {
        String email = uniqueEmail();
        mvc.perform(requestCode(email)).andExpect(status().isAccepted());
        String oldCode = lastCodeSentTo(email);
        mvc.perform(requestCode(email)).andExpect(status().isAccepted());
        String newCode = lastCodeSentTo(email);

        if (!oldCode.equals(newCode)) {
            mvc.perform(verifyCode(email, oldCode)).andExpect(status().isUnauthorized());
        }
        mvc.perform(verifyCode(email, newCode)).andExpect(status().isOk());
    }

    @Test
    void refreshRotatesTokenAndReuseRevokesTheWholeSession() throws Exception {
        Cookie original = loginResult(uniqueEmail()).getResponse().getCookie(COOKIE);

        MvcResult rotated = mvc.perform(refresh(original)).andExpect(status().isOk()).andReturn();
        Cookie next = rotated.getResponse().getCookie(COOKIE);
        assertThat(next.getValue()).isNotEqualTo(original.getValue());
        assertThat(accessToken(rotated)).isNotBlank();

        // Replaying the old token later looks like theft: it fails, and the newer token is revoked too.
        clock.advance(java.time.Duration.ofSeconds(31));
        mvc.perform(refresh(original)).andExpect(status().isUnauthorized());
        mvc.perform(refresh(next)).andExpect(status().isUnauthorized());
    }

    @Test
    void aRefreshRacingAnotherFromTheSameBrowserIsNotTreatedAsTheft() throws Exception {
        Cookie original = loginResult(uniqueEmail()).getResponse().getCookie(COOKIE);
        Cookie first = mvc.perform(refresh(original)).andExpect(status().isOk()).andReturn().getResponse().getCookie(COOKIE);

        // Seconds later the same old cookie arrives again (second tab, or a reload that dropped the response).
        Cookie second = mvc.perform(refresh(original)).andExpect(status().isOk()).andReturn().getResponse().getCookie(COOKIE);

        assertThat(second.getValue()).isNotEqualTo(first.getValue());
        mvc.perform(refresh(first)).andExpect(status().isOk());
    }

    @Test
    void refreshAndLogoutRequireTheClientHeader() throws Exception {
        Cookie cookie = loginResult(uniqueEmail()).getResponse().getCookie(COOKIE);

        mvc.perform(post("/api/v1/auth/refresh").cookie(cookie)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/logout").cookie(cookie)).andExpect(status().isForbidden());
    }

    @Test
    void logoutRevokesSessionAndClearsCookie() throws Exception {
        Cookie cookie = loginResult(uniqueEmail()).getResponse().getCookie(COOKIE);

        MvcResult logout = mvc.perform(post("/api/v1/auth/logout").header(AuthController.CLIENT_HEADER, "web").cookie(cookie))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(logout.getResponse().getCookie(COOKIE).getMaxAge()).isZero();

        mvc.perform(refresh(cookie)).andExpect(status().isUnauthorized());
    }

    @Test
    void codeRequestsAreRateLimitedPerEmail() throws Exception {
        String email = uniqueEmail();
        for (int i = 0; i < 3; i++) {
            mvc.perform(requestCode(email)).andExpect(status().isAccepted());
        }
        mvc.perform(requestCode(email))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void profileNeedsTokenAndCanBeUpdated() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());

        String token = accessToken(loginResult(uniqueEmail()));
        mvc.perform(patch("/api/v1/me")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"  Asha Rao  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Asha Rao"));

        mvc.perform(patch("/api/v1/me")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void malformedInputIsRejected() throws Exception {
        mvc.perform(requestCode("not-an-email")).andExpect(status().isBadRequest());
        mvc.perform(verifyCode(uniqueEmail(), "12ab56")).andExpect(status().isBadRequest());
    }

    // ---- helpers ----

    private MvcResult loginResult(String email) throws Exception {
        mvc.perform(requestCode(email)).andExpect(status().isAccepted());
        return mvc.perform(verifyCode(email, lastCodeSentTo(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn();
    }

    private static org.springframework.test.web.servlet.RequestBuilder requestCode(String email) {
        return post("/api/v1/auth/otp/request")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}");
    }

    private static org.springframework.test.web.servlet.RequestBuilder verifyCode(String email, String code) {
        return post("/api/v1/auth/otp/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"code\":\"" + code + "\"}");
    }

    private static org.springframework.test.web.servlet.RequestBuilder refresh(Cookie cookie) {
        return post("/api/v1/auth/refresh").header(AuthController.CLIENT_HEADER, "web").cookie(cookie);
    }

    private static String accessToken(MvcResult result) throws Exception {
        return JsonPath.read(body(result), "$.accessToken");
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }
}
