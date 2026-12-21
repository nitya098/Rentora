package com.rentora.rent;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Serialises money changes within one tenancy. Charge creation and payment settlement both take this lock,
 * so a receipt's "applied to" is always worked out against a stable set of charges and payments.
 */
final class TenancyBooks {

    private TenancyBooks() {}

    /** Held until the transaction ends. Different tenancies never wait for each other. */
    static void lock(JdbcClient jdbc, UUID tenancyId) {
        jdbc.sql("select pg_advisory_xact_lock(:a, :b)")
                .param("a", (int) (tenancyId.getMostSignificantBits() >>> 32) ^ 0x52454e54) // "RENT"
                .param("b", (int) tenancyId.getLeastSignificantBits())
                .query()
                .singleRow();
    }
}
