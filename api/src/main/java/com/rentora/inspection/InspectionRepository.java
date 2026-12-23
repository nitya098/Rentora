package com.rentora.inspection;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface InspectionRepository extends JpaRepository<Inspection, UUID> {

    List<Inspection> findByTenancyIdOrderByStartedAtAsc(UUID tenancyId);

    Optional<Inspection> findByIdAndTenancyId(UUID id, UUID tenancyId);

    /**
     * For changes: locks the inspection's row until the transaction ends, so changes to one inspection (conditions,
     * photos uploading in the background, reviews, signatures) wait their turn instead of failing the version check.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Inspection> findForUpdateByIdAndTenancyId(UUID id, UUID tenancyId);

    boolean existsByTenancyIdAndType(UUID tenancyId, InspectionType type);

    Optional<Inspection> findByTenancyIdAndType(UUID tenancyId, InspectionType type);
}
