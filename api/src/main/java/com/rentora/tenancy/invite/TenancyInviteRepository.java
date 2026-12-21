package com.rentora.tenancy.invite;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TenancyInviteRepository extends JpaRepository<TenancyInvite, UUID> {

    Optional<TenancyInvite> findByTokenHash(String tokenHash);

    /** Locked so the same link can't be accepted twice by two simultaneous requests. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from TenancyInvite i where i.tokenHash = :tokenHash")
    Optional<TenancyInvite> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    @Query("""
            select i from TenancyInvite i
            where i.tenancyId = :tenancyId and i.acceptedAt is null and i.revokedAt is null and i.expiresAt > :now
            order by i.createdAt desc
            """)
    List<TenancyInvite> findPending(@Param("tenancyId") UUID tenancyId, @Param("now") Instant now);
}
