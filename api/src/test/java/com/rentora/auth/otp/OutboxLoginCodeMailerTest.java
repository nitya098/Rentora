package com.rentora.auth.otp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.rentora.notify.Category;
import com.rentora.notify.Notice;
import com.rentora.notify.Notifier;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OutboxLoginCodeMailerTest {

    @Test
    void loginCodesAreSensitiveAndNeverShownInTheApp() {
        Notifier notifier = mock(Notifier.class);
        new OutboxLoginCodeMailer(notifier).sendLoginCode("a@example.com", "123456", Duration.ofMinutes(10));
        ArgumentCaptor<Notice> sent = ArgumentCaptor.forClass(Notice.class);
        verify(notifier).notify(sent.capture());
        Notice n = sent.getValue();
        assertThat(n.category()).isEqualTo(Category.ACCOUNT);
        assertThat(n.sensitive()).isTrue();
        assertThat(n.inApp()).isFalse();
        assertThat(n.body()).contains("123456").contains("10 minutes");
    }
}
