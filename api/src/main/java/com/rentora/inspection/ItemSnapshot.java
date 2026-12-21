package com.rentora.inspection;

import com.rentora.property.ItemCategory;
import com.rentora.property.RoomType;

/** A room item as it was when the inspection started. */
public record ItemSnapshot(
        String roomName, RoomType roomType, int roomPosition, String name, ItemCategory category, int quantity, int position) {}
