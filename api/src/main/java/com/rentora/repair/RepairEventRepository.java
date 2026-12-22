package com.rentora.repair;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface RepairEventRepository extends JpaRepository<RepairEvent, UUID> {

    List<RepairEvent> findByTicketIdOrderByCreatedAtAsc(UUID ticketId);

    @Query("select e.ticketId, count(e) from RepairEvent e where e.ticketId in :ticketIds and e.kind = com.rentora.repair.RepairEventKind.COMMENT group by e.ticketId")
    List<Object[]> countComments(List<UUID> ticketIds);
}
