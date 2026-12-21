package com.rentora.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.TestcontainersConfiguration;
import com.rentora.auth.otp.LoginCodeMailer;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** End-to-end auth flows against real Postgres and Redis. Emails are captured instead of sent. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthFlowIT {

    private static final String COOKIE = "rentora_refresh";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private StringRedisTemplate redis;

    @MockitoBean
    private LoginCodeMailer mailer;

    @BeforeEach
    void resetRateLimits() {
        redis.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
    }

    @Test
    void firstLoginCreatesAccountAndTokenAccessesProfile() throws Exception {
        String email = uniqueEmail();

        MvcResult first = login(email);
        assertThat(JsonPath.<Boolean>read(body(first), "$.isNewUser")).isTrue();
        Cookie cookie = first.getResponse().getCookie(COOKIE);
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getPath()).isEqualTo("/api/v1/auth");

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + accessToken(first)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));

        MvcResult second = login(email.toUpperCase());
        assertThat(JsonPath.<Boolean>read(body(second), "$.isNewUser")).isFalse();
    }

    @Test
    void unknownAndKnownEmailsGetTheSameResponse() throws Exception {
        String known = uniqueEmail();
        login(known);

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
        Cookie original = login(uniqueEmail()).getResponse().getCookie(COOKIE);

        MvcResult rotated = mvc.perform(refresh(original)).andExpect(status().isOk()).andReturn();
        Cookie next = rotated.getResponse().getCookie(COOKIE);
        assertThat(next.getValue()).isNotEqualTo(original.getValue());
        assertThat(accessToken(rotated)).isNotBlank();

        // Replaying the old token looks like theft: it fails, and the newer token is revoked too.
        mvc.perform(refresh(original)).andExpect(status().isUnauthorized());
        mvc.perform(refresh(next)).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshAndLogoutRequireTheClientHeader() throws Exception {
        Cookie cookie = login(uniqueEmail()).getResponse().getCookie(COOKIE);

        mvc.perform(post("/api/v1/auth/refresh").cookie(cookie)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/logout").cookie(cookie)).andExpect(status().isForbidden());
    }

    @Test
    void logoutRevokesSessionAndClearsCookie() throws Exception {
        Cookie cookie = login(uniqueEmail()).getResponse().getCookie(COOKIE);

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

        String token = accessToken(login(uniqueEmail()));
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

    private MvcResult login(String email) throws Exception {
        mvc.perform(requestCode(email)).andExpect(status().isAccepted());
        return mvc.perform(verifyCode(email, lastCodeSentTo(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn();
    }

    private String lastCodeSentTo(String email) {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(mailer, atLeastOnce()).sendLoginCode(eq(email.toLowerCase()), code.capture(), any(Duration.class));
        List<String> codes = code.getAllValues();
        return codes.get(codes.size() - 1);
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
