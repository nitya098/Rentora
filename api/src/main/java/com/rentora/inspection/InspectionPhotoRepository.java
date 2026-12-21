package com.rentora.inspection;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InspectionPhotoRepository extends JpaRepository<InspectionPhoto, UUID> {}
