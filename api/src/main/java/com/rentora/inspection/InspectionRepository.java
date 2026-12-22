package com.rentora.inspection;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InspectionRepository extends JpaRepository<Inspection, UUID> {

    List<Inspection> findByTenancyIdOrderByStartedAtAsc(UUID tenancyId);

    Optional<Inspection> findByIdAndTenancyId(UUID id, UUID tenancyId);

    boolean existsByTenancyIdAndType(UUID tenancyId, InspectionType type);

    Optional<Inspection> findByTenancyIdAndType(UUID tenancyId, InspectionType type);
}
