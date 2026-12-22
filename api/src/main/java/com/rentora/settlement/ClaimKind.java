package com.rentora.settlement;

public enum ClaimKind {
    DAMAGE("Damage"),
    MISSING_ITEM("Missing item"),
    CLEANING("Cleaning"),
    REPAIR("Repair"),
    UTILITIES("Utility bills"),
    OTHER("Other");

    private final String label;

    ClaimKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
