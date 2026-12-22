package com.rentora.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rentora.common.web.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SettlementClaimTest {

    private final Instant now = Instant.parse("2027-05-01T06:30:00Z");
    private final UUID tenant = UUID.randomUUID();

    private SettlementClaim claim(long amount) {
        return new SettlementClaim(UUID.randomUUID(), 0, ClaimKind.DAMAGE, "Scratch", amount, null, null, now);
    }

    @Test
    void meetingTheCounterOfferSettlesIt() {
        SettlementClaim c = claim(500_000);
        c.dispute(tenant, "Too much", 200_000L, now);
        c.revise(300_000, now);
        assertThat(c.getStatus()).isEqualTo(ClaimStatus.PENDING); // back to the tenants
        assertThat(c.getCounterPaise()).isNull();
        c.dispute(tenant, "Still too much", 250_000L, now);
        c.revise(250_000, now);
        assertThat(c.getStatus()).isEqualTo(ClaimStatus.ACCEPTED);
        assertThat(c.getOriginalPaise()).isEqualTo(500_000);
    }

    @Test
    void amountsOnlyGoDownAndCounterOffersMustBeLower() {
        SettlementClaim c = claim(100_000);
        assertThatThrownBy(() -> c.revise(150_000, now)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> c.dispute(tenant, "x", 100_000L, now)).isInstanceOf(ApiException.class);
        c.accept(tenant, now);
        assertThatThrownBy(() -> c.withdraw(now)).isInstanceOf(ApiException.class);
    }

    @Test
    void onlyUnansweredClaimsAreDeemedAccepted() {
        SettlementClaim pending = claim(100_000);
        SettlementClaim disputed = claim(100_000);
        disputed.dispute(tenant, "No", null, now);
        pending.deemAccepted(now);
        disputed.deemAccepted(now);
        assertThat(pending.getStatus()).isEqualTo(ClaimStatus.DEEMED_ACCEPTED);
        assertThat(disputed.getStatus()).isEqualTo(ClaimStatus.DISPUTED);
    }

    @Test
    void fingerprintChangesWithAnyAgreedDetail() {
        Settlement s = new Settlement(UUID.randomUUID(), UUID.randomUUID(), now);
        SettlementClaim c = claim(100_000);
        Settlement.Totals totals = new Settlement.Totals(5_400_000, 0, 100_000, 5_300_000);
        String a = SettlementFingerprint.of(s, Settlement.AgreementBasis.ALL_ACCEPTED, totals, now, List.of(c));
        assertThat(a).hasSize(64).isEqualTo(SettlementFingerprint.of(s, Settlement.AgreementBasis.ALL_ACCEPTED, totals, now, List.of(c)));
        assertThat(SettlementFingerprint.of(s, Settlement.AgreementBasis.DEADLINE_PASSED, totals, now, List.of(c))).isNotEqualTo(a);
        c.accept(tenant, now);
        assertThat(SettlementFingerprint.of(s, Settlement.AgreementBasis.ALL_ACCEPTED, totals, now, List.of(c))).isNotEqualTo(a);
    }
}
