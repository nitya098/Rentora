package com.rentora.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rentora.common.web.ApiException;
import com.rentora.property.Property;
import com.rentora.property.PropertyDetails;
import com.rentora.property.PropertyType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The two-party confirmation rules, tested without Spring or a database. */
class TenancyTest {

    private final Instant now = Instant.parse("2026-12-21T10:00:00Z");
    private final UUID tenant = UUID.randomUUID();
    private final UUID landlord = UUID.randomUUID();
    private final TenancyTerms terms =
            new TenancyTerms(2_500_000, 10_000_000, 5, LocalDate.of(2027, 1, 1), null, 60);

    private Tenancy newTenancy() {
        Property property = new Property(new PropertyDetails("Home", "Line 1", null, null, "Bengaluru", "Karnataka",
                "560038", PropertyType.APARTMENT), tenant, now);
        return new Tenancy(property, terms, tenant, TenancyRole.TENANT, now);
    }

    @Test
    void startsAsDraftConfirmedByItsCreator() {
        Tenancy tenancy = newTenancy();
        assertThat(tenancy.getStatus()).isEqualTo(TenancyStatus.DRAFT);
        assertThat(tenancy.member(tenant).orElseThrow().hasConfirmed(1)).isTrue();
    }

    @Test
    void becomesActiveOnlyWhenBothSidesConfirmTheSameVersion() {
        Tenancy tenancy = newTenancy();
        tenancy.addMember(landlord, TenancyRole.LANDLORD, now);
        assertThat(tenancy.getStatus()).isEqualTo(TenancyStatus.PENDING_CONFIRMATION);

        tenancy.confirm(landlord, 1, now);
        assertThat(tenancy.getStatus()).isEqualTo(TenancyStatus.ACTIVE);
        assertThat(tenancy.getActivatedAt()).isEqualTo(now);
    }

    @Test
    void changingTermsClearsOtherConfirmationsAndRejectsStaleOnes() {
        Tenancy tenancy = newTenancy();
        tenancy.addMember(landlord, TenancyRole.LANDLORD, now);

        boolean changed = tenancy.updateTerms(
                new TenancyTerms(2_700_000, 10_000_000, 5, LocalDate.of(2027, 1, 1), null, 60), landlord, now);

        assertThat(changed).isTrue();
        assertThat(tenancy.getTermsVersion()).isEqualTo(2);
        assertThat(tenancy.member(tenant).orElseThrow().hasConfirmed(2)).isFalse();
        assertThat(tenancy.member(landlord).orElseThrow().hasConfirmed(2)).isTrue();
        assertThatThrownBy(() -> tenancy.confirm(tenant, 1, now))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("changed");
    }

    @Test
    void savingIdenticalTermsIsNotAChange() {
        Tenancy tenancy = newTenancy();
        assertThat(tenancy.updateTerms(terms, tenant, now)).isFalse();
        assertThat(tenancy.getTermsVersion()).isEqualTo(1);
    }

    @Test
    void activeTenanciesAreLocked() {
        Tenancy tenancy = newTenancy();
        tenancy.addMember(landlord, TenancyRole.LANDLORD, now);
        tenancy.confirm(landlord, 1, now);

        assertThatThrownBy(() -> tenancy.updateTerms(terms, tenant, now)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> tenancy.cancel(now)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> tenancy.addMember(UUID.randomUUID(), TenancyRole.TENANT, now))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void onlyOneLandlordAndNoDuplicateMembers() {
        Tenancy tenancy = newTenancy();
        tenancy.addMember(landlord, TenancyRole.LANDLORD, now);
        assertThatThrownBy(() -> tenancy.addMember(UUID.randomUUID(), TenancyRole.LANDLORD, now))
                .hasMessageContaining("already has a landlord");
        assertThatThrownBy(() -> tenancy.addMember(tenant, TenancyRole.TENANT, now))
                .hasMessageContaining("already part");
    }
}
