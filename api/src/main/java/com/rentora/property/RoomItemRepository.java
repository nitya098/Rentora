package com.rentora.property;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomItemRepository extends JpaRepository<RoomItem, UUID> {}
