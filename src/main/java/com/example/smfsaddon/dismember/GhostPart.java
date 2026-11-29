package com.example.smfsaddon.dismember;

public enum GhostPart {
    LEFT_ARM(1, "left_arm", "left arm"),
    RIGHT_ARM(2, "right_arm", "right arm"),
    HEAD_FRAGMENT(4, "head_fragment", "outer head fragment"),
    LEFT_LEG(8, "left_leg", "left leg"),
    RIGHT_LEG(16, "right_leg", "right leg");

    public static final int ARM_MASK = LEFT_ARM.bit | RIGHT_ARM.bit;
    public static final int LEG_MASK = LEFT_LEG.bit | RIGHT_LEG.bit;
    public static final int LIMB_MASK = ARM_MASK | LEG_MASK;

    public final int bit;
    public final String nameKey;
    public final String fallbackName;

    GhostPart(int bit, String nameKey, String fallbackName) {
        this.bit = bit;
        this.nameKey = nameKey;
        this.fallbackName = fallbackName;
    }

    public boolean isMissing(int missingParts) {
        return (missingParts & bit) != 0;
    }

    public boolean isArm() {
        return (bit & ARM_MASK) != 0;
    }

    public boolean isLeft() {
        return this == LEFT_ARM || this == LEFT_LEG;
    }

    public static GhostPart fromBit(int bit) {
        return switch (bit) {
            case 1 -> LEFT_ARM;
            case 2 -> RIGHT_ARM;
            case 4 -> HEAD_FRAGMENT;
            case 8 -> LEFT_LEG;
            case 16 -> RIGHT_LEG;
            default -> null;
        };
    }
}
