package com.rentora.property;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Entity
@Table(name = "rooms")
public class Room {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "property_id", nullable = false)
    private Property property;

    @Column(nullable = false, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "room_type", nullable = false, length = 30)
    private RoomType roomType;

    @Column(nullable = false)
    private int position;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "room", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<RoomItem> items = new ArrayList<>();

    protected Room() {
        // for JPA
    }

    Room(Property property, String name, RoomType roomType, int position, Instant now) {
        this.property = property;
        this.name = name;
        this.roomType = roomType;
        this.position = position;
        this.createdAt = now;
    }

    public RoomItem addItem(String name, ItemCategory category, int quantity, Instant now) {
        int nextPosition = items.isEmpty() ? 0 : items.get(items.size() - 1).getPosition() + 1;
        RoomItem item = new RoomItem(this, name, category, quantity, nextPosition, now);
        items.add(item);
        return item;
    }

    public Optional<RoomItem> findItem(UUID itemId) {
        return items.stream().filter(i -> i.getId().equals(itemId)).findFirst();
    }

    public void removeItem(RoomItem item) {
        items.remove(item);
    }

    public void rename(String name) {
        this.name = name;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public RoomType getRoomType() {
        return roomType;
    }

    public int getPosition() {
        return position;
    }

    public List<RoomItem> getItems() {
        return items;
    }
}
