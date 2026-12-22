package com.rentora.tenancy.invite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.rentora.notify.Notice;
import com.rentora.notify.Notifier;
import com.rentora.tenancy.TenancyRole;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OutboxInviteMailerTest {

    @Test
    void inviteLinksAreSecretsKeptOutOfTheApp() {
        Notifier notifier = mock(Notifier.class);
        new OutboxInviteMailer(notifier).sendInvite("r@example.com", "Asha", "Koramangala", TenancyRole.LANDLORD,
                "https://rentora.app/invite/secret-token");
        ArgumentCaptor<Notice> sent = ArgumentCaptor.forClass(Notice.class);
        verify(notifier).notify(sent.capture());
        assertThat(sent.getValue().sensitive()).isTrue();
        assertThat(sent.getValue().inApp()).isFalse();
        assertThat(sent.getValue().link()).isNull();
        assertThat(sent.getValue().body()).contains("secret-token");
    }
}
