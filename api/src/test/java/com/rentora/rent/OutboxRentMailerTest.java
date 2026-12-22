package com.rentora.rent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.rentora.notify.Category;
import com.rentora.notify.Notice;
import com.rentora.notify.Notifier;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OutboxRentMailerTest {

    @Test
    void rentEmailsBecomeRentNoticesWithTheirLink() {
        Notifier notifier = mock(Notifier.class);
        new OutboxRentMailer(notifier).reminder("a@example.com", "Asha", "Koramangala", List.of("Rent · Mar 2027: ₹18,000"), true,
                "https://rentora.app/app/tenancies/7d1f0c2a-5a8b-4c55-9a3e-1b2c3d4e5f60/rent");
        ArgumentCaptor<Notice> sent = ArgumentCaptor.forClass(Notice.class);
        verify(notifier).notify(sent.capture());
        assertThat(sent.getValue().category()).isEqualTo(Category.RENT);
        assertThat(sent.getValue().subject()).isEqualTo("Overdue: rent for Koramangala");
        assertThat(sent.getValue().link()).endsWith("/rent");
        assertThat(sent.getValue().sensitive()).isFalse();
    }
}
