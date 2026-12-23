package com.rentora.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rentora.config.RentoraProperties;
import com.rentora.support.IntegrationTest;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.transaction.support.TransactionTemplate;

/** M10: emails through the outbox (commit, retry, give up, wipe secrets) and in-app notifications with preferences. */
class NotificationFlowIT extends IntegrationTest {

    @Autowired
    private Notifier notifier;

    @Autowired
    private OutboxDispatcher dispatcher;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate tx;

    @Autowired
    private RentoraProperties app;

    @Test
    void noticesBecomeEmailsAndInAppNotificationsRespectingPreferences() throws Exception {
        TestUser asha = newUser("Asha Rao");
        String link = app.webUrl().replaceAll("/+$", "") + "/app/tenancies/" + UUID.randomUUID() + "/rent";
        notifier.notify(Notice.of(asha.email(), Category.RENT, "Rent reminder for Koramangala", "Hi Asha,\n\nRent is due on the 5th.\n\n" + link, link));

        mvc.perform(get("/api/v1/notifications/unread-count").header("Authorization", asha.bearer())).andExpect(jsonPath("$.unread").value(1));
        String id = JsonPath.read(json(mvc.perform(get("/api/v1/notifications").header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$.notifications[0].title").value("Rent reminder for Koramangala"))
                .andExpect(jsonPath("$.notifications[0].body").value("Rent is due on the 5th."))
                .andExpect(jsonPath("$.notifications[0].link").value(link.substring(link.indexOf("/app/"))))
                .andExpect(jsonPath("$.notifications[0].category").value("RENT"))
                .andExpect(jsonPath("$.notifications[0].read").value(false))
                .andReturn()), "$.notifications[0].id");
        assertThat(outbox(asha.email(), "PENDING")).isEqualTo(1);

        // Other people can't read or mark someone's notifications.
        TestUser ravi = newUser("Ravi Kumar");
        mvc.perform(post("/api/v1/notifications/" + id + "/read").header("Authorization", ravi.bearer())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/notifications").header("Authorization", ravi.bearer())).andExpect(jsonPath("$.notifications.length()").value(0));
        mvc.perform(post("/api/v1/notifications/" + id + "/read").header("Authorization", asha.bearer())).andExpect(jsonPath("$.unread").value(0));

        // Turning rent emails off keeps the in-app notice but sends no email; account emails can't be turned off.
        mvc.perform(get("/api/v1/me/notification-preferences").header("Authorization", asha.bearer()))
                .andExpect(jsonPath("$[?(@.category=='ACCOUNT')].optional").value(hasItem(false)))
                .andExpect(jsonPath("$[?(@.category=='RENT')].email").value(hasItem(true)));
        mvc.perform(put("/api/v1/me/notification-preferences").header("Authorization", asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("[{\"category\":\"ACCOUNT\",\"email\":false}]")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/me/notification-preferences").header("Authorization", asha.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("[{\"category\":\"RENT\",\"email\":false}]"))
                .andExpect(jsonPath("$[?(@.category=='RENT')].email").value(hasItem(false)));
        notifier.notify(Notice.of(asha.email(), Category.RENT, "Second reminder", "Hi Asha,\n\nStill due.", null));
        assertThat(outbox(asha.email(), "PENDING")).isEqualTo(1);
        mvc.perform(get("/api/v1/notifications/unread-count").header("Authorization", asha.bearer())).andExpect(jsonPath("$.unread").value(1));
        mvc.perform(post("/api/v1/notifications/read-all").header("Authorization", asha.bearer())).andExpect(jsonPath("$.unread").value(0));

        // People without an account (an invitee) get the email only.
        notifier.notify(Notice.of("new.person." + UUID.randomUUID() + "@example.com", Category.RENT, "Hello", "Hi,\n\nWelcome.", null));
    }

    @Test
    void rolledBackChangesSendNothingAndFailuresRetryThenGiveUp() {
        databaseClockAhead();
        String email = "outbox." + UUID.randomUUID() + "@example.com";
        // A change that rolls back takes its email with it.
        tx.executeWithoutResult(s -> {
            notifier.notify(Notice.of(email, Category.RENT, "Never sent", "Hi,\n\nThis change was rolled back.", null));
            s.setRollbackOnly();
        });
        assertThat(outbox(email, null)).isZero();

        // A sensitive email: sent once the mail server answers, then its body is wiped.
        notifier.notify(new Notice(email, Category.ACCOUNT, "123456 is your Rentora login code", "Your code is 123456", null, false, true));
        doThrow(new MailSendException("connection refused")).when(mailTransport).send(any(SimpleMailMessage.class));
        dispatcher.dispatchDue();
        assertThat(jdbc.queryForObject("SELECT attempts FROM outbox_emails WHERE recipient = ?", Integer.class, email)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT last_error FROM outbox_emails WHERE recipient = ?", String.class, email)).contains("connection refused");
        // Not due again until its backoff passes.
        dispatcher.dispatchDue();
        assertThat(jdbc.queryForObject("SELECT attempts FROM outbox_emails WHERE recipient = ?", Integer.class, email)).isEqualTo(1);

        Mockito.reset(mailTransport);
        doNothing().when(mailTransport).send(any(SimpleMailMessage.class));
        jdbc.update("UPDATE outbox_emails SET next_attempt_at = ? WHERE recipient = ?", appTime(Duration.ZERO), email);
        assertThat(dispatcher.dispatchDue()).isGreaterThanOrEqualTo(1);
        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        Mockito.verify(mailTransport, Mockito.atLeastOnce()).send(sent.capture());
        assertThat(sent.getAllValues()).anyMatch(m -> List.of(m.getTo()).contains(email) && m.getText().contains("123456"));
        assertThat(jdbc.queryForObject("SELECT status FROM outbox_emails WHERE recipient = ?", String.class, email)).isEqualTo("SENT");
        assertThat(jdbc.queryForObject("SELECT body FROM outbox_emails WHERE recipient = ?", String.class, email))
                .doesNotContain("123456").isEqualTo(OutboxDispatcher.CLEARED);

        // A message that keeps failing is given up on after the last attempt, and administrators see it.
        String doomed = "doomed." + UUID.randomUUID() + "@example.com";
        notifier.notify(Notice.of(doomed, Category.REPAIRS, "Repair update", "Hi,\n\nUpdate.", null));
        doThrow(new MailSendException("mailbox unavailable")).when(mailTransport).send(any(SimpleMailMessage.class));
        for (int i = 0; i < OutboxDispatcher.MAX_ATTEMPTS; i++) {
            jdbc.update("UPDATE outbox_emails SET next_attempt_at = ? WHERE recipient = ?", appTime(Duration.ZERO), doomed);
            dispatcher.dispatchDue();
        }
        assertThat(jdbc.queryForObject("SELECT status FROM outbox_emails WHERE recipient = ?", String.class, doomed)).isEqualTo("DEAD");
        assertThat(jdbc.queryForObject("SELECT attempts FROM outbox_emails WHERE recipient = ?", Integer.class, doomed))
                .isEqualTo(OutboxDispatcher.MAX_ATTEMPTS);
    }

    @Test
    void claimedRowsAreSkippedByOtherDispatchers() {
        databaseClockAhead();
        String email = "claimed." + UUID.randomUUID() + "@example.com";
        notifier.notify(Notice.of(email, Category.RENT, "Claimed elsewhere", "Hi,\n\nBody.", null));
        // Another instance has it leased for two minutes.
        jdbc.update("UPDATE outbox_emails SET claimed_until = ? WHERE recipient = ?", appTime(Duration.ofMinutes(2)), email);
        doNothing().when(mailTransport).send(any(SimpleMailMessage.class));
        dispatcher.dispatchDue();
        assertThat(jdbc.queryForObject("SELECT status FROM outbox_emails WHERE recipient = ?", String.class, email)).isEqualTo("PENDING");
        // Its lease runs out (that instance crashed): this one sends it.
        jdbc.update("UPDATE outbox_emails SET claimed_until = ? WHERE recipient = ?", appTime(Duration.ofSeconds(-1)), email);
        dispatcher.dispatchDue();
        assertThat(jdbc.queryForObject("SELECT status FROM outbox_emails WHERE recipient = ?", String.class, email)).isEqualTo("SENT");
    }

    /**
     * The dispatcher decides what is due by the application's clock, never the database's, so the times this test
     * writes come from that clock too. Writing them with SQL {@code now()} made the test fail whenever the database's
     * clock ran ahead of the JVM's (common with Docker on Windows and macOS, where Postgres runs in a VM).
     */
    private Timestamp appTime(Duration fromNow) {
        return Timestamp.from(clock.instant().plus(fromNow));
    }

    /**
     * Puts the application clock 2 seconds behind the database's, as a drifting Docker VM can, so these tests fail
     * if anything in the outbox starts comparing database time with application time.
     */
    private void databaseClockAhead() {
        clock.advance(Duration.ofSeconds(-2));
    }

    private int outbox(String email, String status) {
        return status == null
                ? jdbc.queryForObject("SELECT count(*) FROM outbox_emails WHERE recipient = ?", Integer.class, email)
                : jdbc.queryForObject("SELECT count(*) FROM outbox_emails WHERE recipient = ? AND status = ?", Integer.class, email, status);
    }
}
