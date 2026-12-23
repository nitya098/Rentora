package com.rentora.support;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.TestcontainersConfiguration;
import com.rentora.ai.ChatModel;
import com.rentora.auth.otp.LoginCodeMailer;
import com.rentora.inspection.InspectionMailer;
import com.rentora.moveout.MoveOutMailer;
import com.rentora.notify.MailTransport;
import com.rentora.rent.RentMailer;
import com.rentora.repair.RepairMailer;
import com.rentora.settlement.SettlementMailer;
import com.rentora.tenancy.invite.InviteMailer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Base for end-to-end API tests: real Postgres and Redis, emails captured instead of sent. All subclasses
 * share one Spring context (and one pair of containers), because their configuration is identical.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, IntegrationTest.ClockOverride.class})
public abstract class IntegrationTest {

    protected static final String ADMIN_EMAIL = "admin@rentora.test";
    protected static final String METRICS_TOKEN = "test-metrics-token-0123456789abcdef-0123";

    /** Replaces the application clock with one tests can move forward; checks every response against the contract. */
    @TestConfiguration(proxyBeanMethods = false)
    static class ClockOverride {
        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }

        @Bean
        ContractCheck contractCheck() {
            return new ContractCheck();
        }

        @Bean
        MockMvcBuilderCustomizer checkResponsesAgainstTheContract(ContractCheck check) {
            return builder -> builder.alwaysDo(check);
        }
    }

    @Autowired
    private ContractCheck contractCheck;

    @Autowired
    protected TestClock clock;

    @MockitoBean
    protected InspectionMailer inspectionMailer;

    @MockitoBean
    protected RentMailer rentMailer;

    @MockitoBean
    protected MoveOutMailer moveOutMailer;

    @MockitoBean
    protected RepairMailer repairMailer;

    @MockitoBean
    protected SettlementMailer settlementMailer;

    /** Outbox emails are "sent" here; nothing leaves the test. */
    @MockitoBean
    protected MailTransport mailTransport;

    /** Off unless a test stubs it, so tests never call a real AI provider. */
    @MockitoBean
    protected ChatModel chatModel;

    @Autowired
    protected MockMvc mvc;

    @Autowired
    private StringRedisTemplate redis;

    @MockitoBean
    protected LoginCodeMailer loginCodeMailer;

    @MockitoBean
    protected InviteMailer inviteMailer;

    /** Photos go to a throwaway folder instead of ./data/photos. */
    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry registry) throws Exception {
        Path root = Files.createTempDirectory("rentora-photos");
        registry.add("rentora.storage.type", () -> "filesystem");
        registry.add("rentora.storage.filesystem.root", root::toString);
        // Tests run the background jobs themselves, at the moments they choose.
        registry.add("rentora.jobs.enabled", () -> "false");
        // Tests dispatch the outbox themselves (OutboxDispatcher.dispatchDue) against the mocked mail sender.
        registry.add("rentora.outbox.dispatch-enabled", () -> "false");
        registry.add("rentora.demo.enabled", () -> "true");
        registry.add("rentora.admin.admin-emails", () -> ADMIN_EMAIL);
        registry.add("rentora.admin.metrics-token", () -> METRICS_TOKEN);
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    /** Every response this test received matched contract/openapi.json (see ContractCheck). */
    @AfterEach
    void responsesMatchedTheContract() {
        List<String> violations = contractCheck.drain();
        if (!violations.isEmpty()) {
            throw new AssertionError("Responses that don't match contract/openapi.json:\n  " + String.join("\n  ", violations));
        }
    }

    @BeforeEach
    void resetRateLimits() {
        redis.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
    }

    /** A signed-in test user. */
    public record TestUser(String email, String token) {
        public String bearer() {
            return "Bearer " + token;
        }
    }

    protected TestUser newUser(String displayName) throws Exception {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        TestUser user = login(email);
        mvc.perform(patch("/api/v1/me")
                        .header("Authorization", user.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"" + displayName + "\"}"))
                .andExpect(status().isOk());
        return user;
    }

    protected TestUser login(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted());
        MvcResult result = mvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"code\":\"" + lastCodeSentTo(email) + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return new TestUser(email.toLowerCase(), JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken"));
    }

    protected String lastCodeSentTo(String email) {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(loginCodeMailer, atLeastOnce()).sendLoginCode(eq(email.toLowerCase()), code.capture(), any(Duration.class));
        List<String> codes = code.getAllValues();
        return codes.get(codes.size() - 1);
    }

    protected static String json(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }
}
