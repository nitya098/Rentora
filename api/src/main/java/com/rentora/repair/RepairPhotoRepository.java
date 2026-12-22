package com.rentora.repair;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface RepairPhotoRepository extends JpaRepository<RepairPhoto, UUID> {

    List<RepairPhoto> findByTicketIdOrderByReceivedAtAsc(UUID ticketId);

    long countByTicketId(UUID ticketId);

    @Query("select p.ticketId, count(p) from RepairPhoto p where p.ticketId in :ticketIds group by p.ticketId")
    List<Object[]> countByTicket(List<UUID> ticketIds);
}
