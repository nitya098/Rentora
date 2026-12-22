package com.rentora.repair;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface RepairTicketRepository extends JpaRepository<RepairTicket, UUID> {

    List<RepairTicket> findByTenancyId(UUID tenancyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RepairTicket t where t.id = :id and t.tenancyId = :tenancyId")
    Optional<RepairTicket> findForUpdate(UUID id, UUID tenancyId);

    @Query("select coalesce(max(t.number), 0) from RepairTicket t where t.tenancyId = :tenancyId")
    int maxNumber(UUID tenancyId);

    @Query("select t.id from RepairTicket t where t.status = com.rentora.repair.RepairStatus.OPEN "
            + "and t.responseDueAt < :now and t.overdueNotifiedAt is null")
    List<UUID> findOverdueUnnotified(Instant now);

    @Query("select t.id from RepairTicket t where t.status = com.rentora.repair.RepairStatus.RESOLVED and t.resolvedAt < :before")
    List<UUID> findResolvedBefore(Instant before);
}
