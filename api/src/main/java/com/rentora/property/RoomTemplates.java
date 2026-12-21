package com.rentora.property;

import static com.rentora.property.ItemCategory.APPLIANCE;
import static com.rentora.property.ItemCategory.CEILING;
import static com.rentora.property.ItemCategory.DOOR;
import static com.rentora.property.ItemCategory.ELECTRICAL;
import static com.rentora.property.ItemCategory.FIXTURE;
import static com.rentora.property.ItemCategory.FLOOR;
import static com.rentora.property.ItemCategory.FURNITURE;
import static com.rentora.property.ItemCategory.KEYS;
import static com.rentora.property.ItemCategory.METER;
import static com.rentora.property.ItemCategory.PLUMBING;
import static com.rentora.property.ItemCategory.WALLS;
import static com.rentora.property.ItemCategory.WINDOW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Starting checklists for common Indian homes. They save typing and, more importantly, remind people of
 * things that are easy to forget at move-in (meter readings, keys, geyser, chimney). Everything can be
 * edited afterwards.
 */
public final class RoomTemplates {

    public record ItemTemplate(String name, ItemCategory category) {}

    public record RoomTemplate(String name, RoomType type) {}

    public enum Layout {
        RK_1,
        BHK_1,
        BHK_2,
        BHK_3,
        BHK_4,
        EMPTY
    }

    private static final Map<RoomType, List<ItemTemplate>> ITEMS = Map.of(
            RoomType.GENERAL, List.of(
                    new ItemTemplate("Keys handed over", KEYS),
                    new ItemTemplate("Electricity meter reading", METER),
                    new ItemTemplate("Water meter / connection", METER),
                    new ItemTemplate("Gas connection", FIXTURE),
                    new ItemTemplate("Main door and lock", DOOR)),
            RoomType.LIVING, List.of(
                    new ItemTemplate("Walls and paint", WALLS),
                    new ItemTemplate("Floor", FLOOR),
                    new ItemTemplate("Ceiling", CEILING),
                    new ItemTemplate("Windows and grills", WINDOW),
                    new ItemTemplate("Lights and fans", ELECTRICAL),
                    new ItemTemplate("Switches and sockets", ELECTRICAL)),
            RoomType.BEDROOM, List.of(
                    new ItemTemplate("Walls and paint", WALLS),
                    new ItemTemplate("Floor", FLOOR),
                    new ItemTemplate("Ceiling", CEILING),
                    new ItemTemplate("Door and lock", DOOR),
                    new ItemTemplate("Windows and grills", WINDOW),
                    new ItemTemplate("Wardrobe", FURNITURE),
                    new ItemTemplate("Lights and fans", ELECTRICAL),
                    new ItemTemplate("Switches and sockets", ELECTRICAL)),
            RoomType.KITCHEN, List.of(
                    new ItemTemplate("Walls and tiles", WALLS),
                    new ItemTemplate("Floor", FLOOR),
                    new ItemTemplate("Counter and sink", FIXTURE),
                    new ItemTemplate("Taps", PLUMBING),
                    new ItemTemplate("Cabinets", FURNITURE),
                    new ItemTemplate("Chimney or exhaust fan", APPLIANCE),
                    new ItemTemplate("Switches and sockets", ELECTRICAL)),
            RoomType.BATHROOM, List.of(
                    new ItemTemplate("Walls and tiles", WALLS),
                    new ItemTemplate("Floor", FLOOR),
                    new ItemTemplate("Door and lock", DOOR),
                    new ItemTemplate("Taps and shower", PLUMBING),
                    new ItemTemplate("Toilet and flush", PLUMBING),
                    new ItemTemplate("Washbasin and mirror", FIXTURE),
                    new ItemTemplate("Geyser", APPLIANCE),
                    new ItemTemplate("Exhaust fan", ELECTRICAL)),
            RoomType.BALCONY, List.of(
                    new ItemTemplate("Floor", FLOOR),
                    new ItemTemplate("Railing", FIXTURE),
                    new ItemTemplate("Door", DOOR),
                    new ItemTemplate("Lights", ELECTRICAL)),
            RoomType.DINING, List.of(
                    new ItemTemplate("Walls and paint", WALLS),
                    new ItemTemplate("Floor", FLOOR),
                    new ItemTemplate("Lights and fans", ELECTRICAL)),
            RoomType.STUDY, List.of(
                    new ItemTemplate("Walls and paint", WALLS),
                    new ItemTemplate("Floor", FLOOR),
                    new ItemTemplate("Windows", WINDOW),
                    new ItemTemplate("Lights and fans", ELECTRICAL)),
            RoomType.UTILITY, List.of(
                    new ItemTemplate("Floor", FLOOR),
                    new ItemTemplate("Washing machine point", PLUMBING),
                    new ItemTemplate("Taps", PLUMBING)),
            RoomType.OTHER, List.of(
                    new ItemTemplate("Walls", WALLS),
                    new ItemTemplate("Floor", FLOOR)));

    private RoomTemplates() {}

    public static List<ItemTemplate> defaultItems(RoomType type) {
        return ITEMS.getOrDefault(type, List.of());
    }

    public static List<RoomTemplate> rooms(Layout layout) {
        List<RoomTemplate> rooms = new ArrayList<>();
        if (layout == Layout.EMPTY) {
            return rooms;
        }
        rooms.add(new RoomTemplate("Entrance, meters and keys", RoomType.GENERAL));
        int bedrooms = switch (layout) {
            case RK_1 -> 0;
            case BHK_1 -> 1;
            case BHK_2 -> 2;
            case BHK_3 -> 3;
            case BHK_4 -> 4;
            case EMPTY -> 0;
        };
        rooms.add(new RoomTemplate(layout == Layout.RK_1 ? "Room" : "Living room", layout == Layout.RK_1 ? RoomType.BEDROOM : RoomType.LIVING));
        rooms.add(new RoomTemplate("Kitchen", RoomType.KITCHEN));
        for (int i = 1; i <= bedrooms; i++) {
            rooms.add(new RoomTemplate(bedrooms == 1 ? "Bedroom" : "Bedroom " + i, RoomType.BEDROOM));
        }
        int bathrooms = Math.max(1, Math.min(bedrooms, 3));
        for (int i = 1; i <= bathrooms; i++) {
            rooms.add(new RoomTemplate(bathrooms == 1 ? "Bathroom" : "Bathroom " + i, RoomType.BATHROOM));
        }
        if (bedrooms >= 1) {
            rooms.add(new RoomTemplate("Balcony", RoomType.BALCONY));
        }
        return rooms;
    }
}
