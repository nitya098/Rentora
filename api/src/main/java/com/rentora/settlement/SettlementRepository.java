package com.rentora.settlement;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface SettlementRepository extends JpaRepository<Settlement, UUID> {

    Optional<Settlement> findByTenancyId(UUID tenancyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Settlement s where s.tenancyId = :tenancyId")
    Optional<Settlement> findByTenancyIdForUpdate(UUID tenancyId);
}
