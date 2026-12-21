package com.rentora.property;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** A rented home. Its rooms and items become the move-in inspection checklist (M3). */
@Entity
@Table(name = "properties")
public class Property {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 80)
    private String nickname;

    @Column(name = "address_line1", nullable = false, length = 200)
    private String addressLine1;

    @Column(name = "address_line2", length = 200)
    private String addressLine2;

    @Column(length = 100)
    private String locality;

    @Column(nullable = false, length = 100)
    private String city;

    @Column(nullable = false, length = 100)
    private String state;

    @Column(nullable = false, length = 6)
    private String pincode;

    @Enumerated(EnumType.STRING)
    @Column(name = "property_type", nullable = false, length = 30)
    private PropertyType propertyType;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "property", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<Room> rooms = new ArrayList<>();

    protected Property() {
        // for JPA
    }

    public Property(PropertyDetails details, UUID createdBy, Instant now) {
        apply(details);
        this.createdBy = createdBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Replaces the editable details. Returns true if anything actually changed. */
    public boolean update(PropertyDetails details, Instant now) {
        if (details.equals(details())) {
            return false;
        }
        apply(details);
        this.updatedAt = now;
        return true;
    }

    private void apply(PropertyDetails d) {
        this.nickname = d.nickname();
        this.addressLine1 = d.addressLine1();
        this.addressLine2 = d.addressLine2();
        this.locality = d.locality();
        this.city = d.city();
        this.state = d.state();
        this.pincode = d.pincode();
        this.propertyType = d.propertyType();
    }

    public PropertyDetails details() {
        return new PropertyDetails(nickname, addressLine1, addressLine2, locality, city, state, pincode, propertyType);
    }

    public Room addRoom(String name, RoomType type, Instant now) {
        int position = rooms.isEmpty() ? 0 : rooms.get(rooms.size() - 1).getPosition() + 1;
        Room room = new Room(this, name, type, position, now);
        rooms.add(room);
        return room;
    }

    public Optional<Room> findRoom(UUID roomId) {
        return rooms.stream().filter(r -> r.getId().equals(roomId)).findFirst();
    }

    public void removeRoom(Room room) {
        rooms.remove(room);
    }

    public UUID getId() {
        return id;
    }

    public String getNickname() {
        return nickname;
    }

    public String getCity() {
        return city;
    }

    public List<Room> getRooms() {
        return rooms;
    }
}
