package com.rentora.tenancy;

import com.rentora.audit.AuditLog;
import com.rentora.common.web.ApiException;
import com.rentora.property.Property;
import com.rentora.property.Room;
import com.rentora.property.RoomItem;
import com.rentora.property.RoomItemRepository;
import com.rentora.property.RoomRepository;
import com.rentora.property.RoomTemplates;
import com.rentora.tenancy.TenancyRequests.ItemRequest;
import com.rentora.tenancy.TenancyRequests.RoomRequest;
import com.rentora.tenancy.TenancyViews.RoomView;
import com.rentora.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rooms and items: the checklist for the move-in inspection. Any member can edit them, and every change is
 * audited. They are not part of the confirmed terms; the inspection in M3 is where both sides sign off on
 * each item's condition.
 */
@Service
public class RoomService {

    /** Keeps a single inspection to a size people will actually complete. */
    static final int MAX_ROOMS = 30;
    static final int MAX_ITEMS_PER_ROOM = 40;

    private final TenancyAccess access;
    private final RoomRepository rooms;
    private final RoomItemRepository items;
    private final UserRepository users;
    private final AuditLog audit;
    private final Clock clock;

    public RoomService(TenancyAccess access, RoomRepository rooms, RoomItemRepository items, UserRepository users,
            AuditLog audit, Clock clock) {
        this.access = access;
        this.rooms = rooms;
        this.items = items;
        this.users = users;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public RoomView addRoom(UUID tenancyId, UUID userId, RoomRequest request) {
        Property property = editableProperty(tenancyId, userId);
        if (property.getRooms().size() >= MAX_ROOMS) {
            throw new ApiException(HttpStatus.CONFLICT, "Too many rooms", "A property can have at most " + MAX_ROOMS + " rooms.");
        }
        Instant now = clock.instant();
        Room room = property.addRoom(request.name().strip(), request.roomType(), now);
        if (request.withDefaultItems()) {
            RoomTemplates.defaultItems(request.roomType()).forEach(t -> room.addItem(t.name(), t.category(), 1, now));
        }
        rooms.save(room);
        audit.record(tenancyId, userId, "ROOM_ADDED", "%s added the room “%s”".formatted(name(userId), room.getName()));
        return TenancyMapper.room(room);
    }

    @Transactional
    public RoomView renameRoom(UUID tenancyId, UUID userId, UUID roomId, String newName) {
        Room room = room(editableProperty(tenancyId, userId), roomId);
        String old = room.getName();
        room.rename(newName.strip());
        if (!old.equals(room.getName())) {
            audit.record(tenancyId, userId, "ROOM_RENAMED",
                    "%s renamed “%s” to “%s”".formatted(name(userId), old, room.getName()));
        }
        return TenancyMapper.room(room);
    }

    @Transactional
    public void deleteRoom(UUID tenancyId, UUID userId, UUID roomId) {
        Property property = editableProperty(tenancyId, userId);
        Room room = room(property, roomId);
        property.removeRoom(room);
        audit.record(tenancyId, userId, "ROOM_REMOVED", "%s removed the room “%s”".formatted(name(userId), room.getName()));
    }

    @Transactional
    public RoomView addItem(UUID tenancyId, UUID userId, UUID roomId, ItemRequest request) {
        Room room = room(editableProperty(tenancyId, userId), roomId);
        if (room.getItems().size() >= MAX_ITEMS_PER_ROOM) {
            throw new ApiException(HttpStatus.CONFLICT, "Too many items",
                    "A room can have at most " + MAX_ITEMS_PER_ROOM + " items.");
        }
        RoomItem item = room.addItem(request.name().strip(), request.category(), request.quantity(), clock.instant());
        items.save(item);
        audit.record(tenancyId, userId, "ITEM_ADDED",
                "%s added “%s” to %s".formatted(name(userId), item.getName(), room.getName()));
        return TenancyMapper.room(room);
    }

    @Transactional
    public RoomView updateItem(UUID tenancyId, UUID userId, UUID roomId, UUID itemId, ItemRequest request) {
        Room room = room(editableProperty(tenancyId, userId), roomId);
        RoomItem item = room.findItem(itemId).orElseThrow(RoomService::itemNotFound);
        item.update(request.name().strip(), request.category(), request.quantity());
        audit.record(tenancyId, userId, "ITEM_CHANGED",
                "%s edited “%s” in %s".formatted(name(userId), item.getName(), room.getName()));
        return TenancyMapper.room(room);
    }

    @Transactional
    public RoomView deleteItem(UUID tenancyId, UUID userId, UUID roomId, UUID itemId) {
        Room room = room(editableProperty(tenancyId, userId), roomId);
        RoomItem item = room.findItem(itemId).orElseThrow(RoomService::itemNotFound);
        room.removeItem(item);
        audit.record(tenancyId, userId, "ITEM_REMOVED",
                "%s removed “%s” from %s".formatted(name(userId), item.getName(), room.getName()));
        return TenancyMapper.room(room);
    }

    private Property editableProperty(UUID tenancyId, UUID userId) {
        Tenancy tenancy = access.requireMember(tenancyId, userId);
        if (tenancy.getStatus() == TenancyStatus.CANCELLED) {
            throw new ApiException(HttpStatus.CONFLICT, "Tenancy cancelled", "This tenancy has been cancelled.");
        }
        return tenancy.getProperty();
    }

    private static Room room(Property property, UUID roomId) {
        return property.findRoom(roomId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Room not found", "We couldn't find that room."));
    }

    private static ApiException itemNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "Item not found", "We couldn't find that item.");
    }

    private String name(UUID userId) {
        return TenancyMapper.displayName(users.findById(userId).orElse(null));
    }
}
