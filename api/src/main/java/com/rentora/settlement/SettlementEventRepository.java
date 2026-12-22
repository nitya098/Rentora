package com.rentora.settlement;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SettlementEventRepository extends JpaRepository<SettlementEvent, UUID> {

    List<SettlementEvent> findBySettlementIdOrderByCreatedAtAsc(UUID settlementId);
}
