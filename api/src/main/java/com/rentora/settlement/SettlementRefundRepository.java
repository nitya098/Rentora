package com.rentora.settlement;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SettlementRefundRepository extends JpaRepository<SettlementRefund, UUID> {

    List<SettlementRefund> findBySettlementIdOrderByRecordedAtDesc(UUID settlementId);
}
