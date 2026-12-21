package com.rentora.inspection;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AmendmentRepository extends JpaRepository<Amendment, UUID> {

    List<Amendment> findByInspectionIdOrderByCreatedAtAsc(UUID inspectionId);
}
