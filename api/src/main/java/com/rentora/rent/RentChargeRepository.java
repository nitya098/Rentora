package com.rentora.rent;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RentChargeRepository extends JpaRepository<RentCharge, UUID> {

    /** The order payments are applied in: oldest due first, the deposit before rent on the same day. */
    @Query("select c from RentCharge c where c.tenancyId = :tenancyId order by c.dueDate, c.kind, c.period")
    List<RentCharge> findForTenancy(UUID tenancyId);
}
