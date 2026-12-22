package com.rentora.tenancy;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TenancyNoticeRepository extends JpaRepository<TenancyNotice, UUID> {

    @Query("select n from TenancyNotice n where n.tenancyId = :tenancyId and n.withdrawnAt is null")
    Optional<TenancyNotice> findActive(UUID tenancyId);
}
