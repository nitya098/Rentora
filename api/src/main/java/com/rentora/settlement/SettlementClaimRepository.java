package com.rentora.settlement;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SettlementClaimRepository extends JpaRepository<SettlementClaim, UUID> {

    List<SettlementClaim> findBySettlementIdOrderByPosition(UUID settlementId);
}
