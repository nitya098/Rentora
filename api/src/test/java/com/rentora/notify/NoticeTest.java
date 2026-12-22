package com.rentora.notify;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NoticeTest {

    @Test
    void readsTheLinkTenancyAndSummaryFromAnEmail() {
        UUID tenancy = UUID.randomUUID();
        Notice n = Notice.of("a@example.com", Category.RENT, "Receipt R-1", """
                Hi Asha,

                A payment of ₹18,000 for Koramangala 1BHK has been recorded on Rentora.
                Receipt number: R-1.

                Download the receipt here:
                https://rentora.app/app/tenancies/%s/rent
                """.formatted(tenancy));
        assertThat(n.link()).isEqualTo("https://rentora.app/app/tenancies/" + tenancy + "/rent");
        assertThat(n.tenancyId()).isEqualTo(tenancy);
        assertThat(n.summary()).isEqualTo("A payment of ₹18,000 for Koramangala 1BHK has been recorded on Rentora. Receipt number: R-1.");
        assertThat(n.inApp()).isTrue();
        assertThat(n.sensitive()).isFalse();
        assertThat(Notice.of("a@example.com", Category.RENT, "s", "No link here.").link()).isNull();
    }

    @Test
    void backoffDoublesUpToSixHours() {
        assertThat(OutboxDispatcher.backoff(1)).isEqualTo(Duration.ofSeconds(30));
        assertThat(OutboxDispatcher.backoff(2)).isEqualTo(Duration.ofMinutes(1));
        assertThat(OutboxDispatcher.backoff(5)).isEqualTo(Duration.ofMinutes(8));
        assertThat(OutboxDispatcher.backoff(30)).isEqualTo(Duration.ofHours(6));
    }
}
