package com.example.smfsaddon.dismember;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

public record GhostCut(int firstUnits, Vec3d normal) {
    public static final int WHOLE = 10_000;

    public static GhostCut anatomical(long seed, float bodyYaw) {
        Random random = new Random(seed);
        int firstPercent = random.nextBoolean() ? 40 : 50;
        Vec3d axis = random.nextBoolean() ? new Vec3d(0, 1, 0) : leftAxis(bodyYaw);
        return new GhostCut(firstPercent * 100, random.nextBoolean() ? axis : axis.negate());
    }

    public static GhostCut fromAppearance(NbtCompound appearance) {
        if (isExplicit(appearance)) {
            return new GhostCut(appearance.getInt("CutUnits"), new Vec3d(appearance.getDouble("CutX"),
                    appearance.getDouble("CutY"), appearance.getDouble("CutZ")))
                    .atYaw(appearance.getFloat("BodyYaw"));
        }
        long seed = appearance.getLong("Seed");
        return appearance.getBoolean("Anatomical") ? anatomical(seed, appearance.getFloat("BodyYaw")) : fromSeed(seed);
    }

    public static Vec3d leftAxis(float bodyYaw) {
        double radians = Math.toRadians(bodyYaw);
        return new Vec3d(Math.cos(radians), 0, Math.sin(radians));
    }

    public static GhostCut fromSeed(long seed) {
        Random random = new Random(seed);
        int firstPercent = random.nextBoolean() ? 40 : 50;
        return spherical(random, firstPercent * 100);
    }

    public static GhostCut random(long seed) {
        Random random = new Random(seed);
        return spherical(random, 1 + random.nextInt(WHOLE - 1));
    }

    private static GhostCut spherical(Random random, int units) {
        double height = random.nextDouble() * 2 - 1;
        double azimuth = random.nextDouble() * Math.PI * 2;
        double horizontal = Math.sqrt(1 - height * height);
        return new GhostCut(units, new Vec3d(horizontal * Math.cos(azimuth), height, horizontal * Math.sin(azimuth)));
    }

    public GhostCut atYaw(float bodyYaw) {
        Vec3d left = leftAxis(bodyYaw);
        return new GhostCut(firstUnits, new Vec3d(normal.x * left.x - normal.z * left.z, normal.y,
                normal.x * left.z + normal.z * left.x));
    }

    public void writeLocal(NbtCompound appearance) {
        appearance.putInt("CutVersion", 1);
        appearance.putInt("CutUnits", firstUnits);
        appearance.putDouble("CutX", normal.x);
        appearance.putDouble("CutY", normal.y);
        appearance.putDouble("CutZ", normal.z);
    }

    public static boolean isExplicit(NbtCompound appearance) {
        return appearance.getInt("CutVersion") == 1;
    }

    public static boolean isFragment(int units) {
        return units > 0 && units < WHOLE;
    }

    public static int legacyUnits(int percent) {
        return percent > 0 && percent < 100 ? percent * 100 : 0;
    }

    public static int appearanceUnits(NbtCompound appearance) {
        if (!isExplicit(appearance)) return legacyUnits(appearance.getInt("Percent"));
        int first = appearance.getInt("CutUnits");
        return isFragment(first) ? (appearance.getBoolean("Positive") ? WHOLE - first : first) : 0;
    }

    public static String percentText(int units) {
        return java.math.BigDecimal.valueOf(units, 2).stripTrailingZeros().toPlainString();
    }

    public int units(boolean positive) {
        return positive ? WHOLE - firstUnits : firstUnits;
    }

    public int share(int total, boolean positive) {
        int first = (int) ((total * (long) firstUnits + WHOLE / 2) / WHOLE);
        return positive ? total - first : first;
    }
}
