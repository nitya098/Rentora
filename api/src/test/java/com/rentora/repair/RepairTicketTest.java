package com.rentora.repair;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rentora.common.web.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RepairTicketTest {

    private final Instant t0 = Instant.parse("2027-03-01T05:00:00Z");

    private RepairTicket ticket(RepairUrgency urgency) {
        return new RepairTicket(UUID.randomUUID(), 1, "Leaking tap", "Kitchen tap drips", RepairCategory.PLUMBING,
                urgency, "Kitchen", UUID.randomUUID(), t0);
    }

    @Test
    void responseTimeDependsOnUrgency() {
        assertThat(ticket(RepairUrgency.URGENT).getResponseDueAt()).isEqualTo(t0.plus(Duration.ofHours(24)));
        assertThat(ticket(RepairUrgency.LOW).getResponseDueAt()).isEqualTo(t0.plus(Duration.ofDays(7)));
        RepairTicket urgent = ticket(RepairUrgency.URGENT);
        assertThat(urgent.isOverdue(t0.plus(Duration.ofHours(23)))).isFalse();
        assertThat(urgent.isOverdue(t0.plus(Duration.ofHours(25)))).isTrue();
        urgent.acknowledge(t0.plus(Duration.ofHours(30)));
        assertThat(urgent.isOverdue(t0.plus(Duration.ofHours(31)))).isFalse();
    }

    @Test
    void followsTheLifecycle() {
        RepairTicket t = ticket(RepairUrgency.NORMAL);
        t.start(t0.plusSeconds(60));
        assertThat(t.getAcknowledgedAt()).isEqualTo(t0.plusSeconds(60));
        assertThatThrownBy(() -> t.cancel(t0)).isInstanceOf(ApiException.class);
        t.resolve(250_000L, CostBorneBy.LANDLORD, t0.plusSeconds(120));
        assertThat(t.getStatus()).isEqualTo(RepairStatus.RESOLVED);
        assertThat(t.getCostPaise()).isEqualTo(250_000L);

        Instant reopened = t0.plus(Duration.ofDays(1));
        t.reopen(reopened);
        assertThat(t.getStatus()).isEqualTo(RepairStatus.OPEN);
        assertThat(t.getResponseDueAt()).isEqualTo(reopened.plus(Duration.ofDays(3)));
        assertThat(t.getAcknowledgedAt()).isNull();

        t.resolve(null, CostBorneBy.TENANT, reopened.plusSeconds(1));
        assertThat(t.getCostBorneBy()).isNull(); // no cost, nothing to attribute
        t.close(reopened.plusSeconds(2));
        assertThat(t.getStatus().isFinished()).isTrue();
        assertThatThrownBy(() -> t.reopen(reopened)).isInstanceOf(ApiException.class);
    }

    @Test
    void onlyNewTicketsAreAcknowledged() {
        RepairTicket t = ticket(RepairUrgency.NORMAL);
        t.acknowledge(t0);
        assertThatThrownBy(() -> t.acknowledge(t0)).isInstanceOf(ApiException.class);
        t.cancel(t0);
        assertThat(t.getStatus()).isEqualTo(RepairStatus.CANCELLED);
        assertThatThrownBy(() -> t.resolve(null, null, t0)).isInstanceOf(ApiException.class);
    }
}
