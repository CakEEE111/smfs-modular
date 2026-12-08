package com.example.smfsaddon.dismember;

import com.xie.smfs.registry.ModItems;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.Vec3d;

public record SpearCutSettings(boolean free, float azimuth, float elevation, int units) {
    private static final String KEY = "SmfsAddonSpearCut";
    private static final SpearCutSettings DEFAULT = new SpearCutSettings(false, 0, 45, 5000);
    private static final ThreadLocal<ItemStack> MEDIUM_WEAPON = new ThreadLocal<>();

    public static boolean supports(ItemStack stack) {
        return stack.isOf(ModItems.FISSURED_SPEAR_PURPLE) || stack.isOf(ModItems.FISSURED_SPEAR_RED)
                || stack.isOf(ModItems.WISH_SPEAR);
    }

    public boolean valid() {
        return Float.isFinite(azimuth) && Math.abs(azimuth) <= 180
                && Float.isFinite(elevation) && Math.abs(elevation) <= 90 && GhostCut.isFragment(units);
    }

    public static SpearCutSettings read(ItemStack stack) {
        NbtCompound tag = supports(stack) ? stack.getSubNbt(KEY) : null;
        if (tag == null) return DEFAULT;
        var settings = new SpearCutSettings(tag.getBoolean("Free"), tag.getFloat("Azimuth"), tag.getFloat("Elevation"),
                tag.getInt("Units"));
        return settings.valid() ? settings : DEFAULT;
    }

    public void write(ItemStack stack) {
        if (!valid() || !supports(stack)) return;
        NbtCompound tag = stack.getOrCreateSubNbt(KEY);
        tag.putBoolean("Free", free);
        tag.putFloat("Azimuth", azimuth);
        tag.putFloat("Elevation", elevation);
        tag.putInt("Units", units);
    }

    public GhostCut preset() {
        return new GhostCut(units, Vec3d.fromPolar(-elevation, azimuth).normalize());
    }

    public GhostCut resolve(long seed) {
        return free ? preset() : GhostCut.random(seed);
    }

    public static void withWeapon(ItemStack stack, Runnable attack) {
        ItemStack previous = MEDIUM_WEAPON.get();
        MEDIUM_WEAPON.set(stack);
        try {
            attack.run();
        } finally {
            if (previous == null) MEDIUM_WEAPON.remove();
            else MEDIUM_WEAPON.set(previous);
        }
    }

    public static ItemStack mediumWeapon(Item item) {
        ItemStack stack = MEDIUM_WEAPON.get();
        return stack != null && stack.isOf(item) ? stack : ItemStack.EMPTY;
    }
}
