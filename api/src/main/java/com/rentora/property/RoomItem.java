package com.rentora.property;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Something in a room whose condition is recorded at move-in and move-out (a wall, a tap, a wardrobe). */
@Entity
@Table(name = "room_items")
public class RoomItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    @Column(nullable = false, length = 80)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ItemCategory category;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private int position;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RoomItem() {
        // for JPA
    }

    RoomItem(Room room, String name, ItemCategory category, int quantity, int position, Instant now) {
        this.room = room;
        this.name = name;
        this.category = category;
        this.quantity = quantity;
        this.position = position;
        this.createdAt = now;
    }

    public void update(String name, ItemCategory category, int quantity) {
        this.name = name;
        this.category = category;
        this.quantity = quantity;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public ItemCategory getCategory() {
        return category;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getPosition() {
        return position;
    }
}
