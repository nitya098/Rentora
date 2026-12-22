package com.rentora.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.rentora.notify.Category;
import com.rentora.notify.Notice;
import com.rentora.notify.Notifier;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OutboxSettlementMailerTest {

    @Test
    void settlementUpdatesBecomeSettlementNotices() {
        Notifier notifier = mock(Notifier.class);
        new OutboxSettlementMailer(notifier).update("a@example.com", "Asha", "Koramangala", "Ravi proposed the deposit settlement",
                "Deductions: ₹3,000", "https://rentora.app/app/tenancies/7d1f0c2a-5a8b-4c55-9a3e-1b2c3d4e5f60/settlement");
        ArgumentCaptor<Notice> sent = ArgumentCaptor.forClass(Notice.class);
        verify(notifier).notify(sent.capture());
        assertThat(sent.getValue().category()).isEqualTo(Category.SETTLEMENT);
        assertThat(sent.getValue().subject()).isEqualTo("Ravi proposed the deposit settlement · Koramangala");
        assertThat(sent.getValue().link()).endsWith("/settlement");
    }
}
