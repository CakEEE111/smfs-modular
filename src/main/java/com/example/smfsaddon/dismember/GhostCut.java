package com.example.smfsaddon.dismember;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

public record GhostCut(int firstPercent, Vec3d normal) {
    public static GhostCut anatomical(long seed, float bodyYaw) {
        Random random = new Random(seed);
        int firstPercent = random.nextBoolean() ? 40 : 50;
        Vec3d axis = random.nextBoolean() ? new Vec3d(0, 1, 0) : leftAxis(bodyYaw);
        return new GhostCut(firstPercent, random.nextBoolean() ? axis : axis.negate());
    }

    public static GhostCut fromAppearance(NbtCompound appearance) {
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
        double height = random.nextDouble() * 2 - 1;
        double azimuth = random.nextDouble() * Math.PI * 2;
        double horizontal = Math.sqrt(1 - height * height);
        return new GhostCut(firstPercent, new Vec3d(horizontal * Math.cos(azimuth), height, horizontal * Math.sin(azimuth)));
    }

    public int percent(boolean positive) {
        return positive ? 100 - firstPercent : firstPercent;
    }

    public int share(int total, boolean positive) {
        int first = (int) ((total * (long) firstPercent + 50) / 100);
        return positive ? total - first : first;
    }
}
