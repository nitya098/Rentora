package com.rentora.property;

import static org.assertj.core.api.Assertions.assertThat;

import com.rentora.property.RoomTemplates.Layout;
import com.rentora.property.RoomTemplates.RoomTemplate;
import org.junit.jupiter.api.Test;

class RoomTemplatesTest {

    @Test
    void twoBhkHasTwoBedroomsTwoBathroomsAndTheEssentials() {
        assertThat(RoomTemplates.rooms(Layout.BHK_2)).extracting(RoomTemplate::name).containsExactly(
                "Entrance, meters and keys", "Living room", "Kitchen", "Bedroom 1", "Bedroom 2",
                "Bathroom 1", "Bathroom 2", "Balcony");
    }

    @Test
    void oneRkIsASingleRoomWithKitchenAndBathroom() {
        assertThat(RoomTemplates.rooms(Layout.RK_1)).extracting(RoomTemplate::name)
                .containsExactly("Entrance, meters and keys", "Room", "Kitchen", "Bathroom");
    }

    @Test
    void emptyLayoutHasNoRooms() {
        assertThat(RoomTemplates.rooms(Layout.EMPTY)).isEmpty();
    }

    @Test
    void everyRoomTypeHasStartingItems() {
        for (RoomType type : RoomType.values()) {
            assertThat(RoomTemplates.defaultItems(type)).as(type.name()).isNotEmpty();
        }
    }
}
