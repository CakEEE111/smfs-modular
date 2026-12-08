package com.example.smfsaddon.dismember;

import com.example.smfsaddon.SmfsAddon;
import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.xie.smfs.effect.SpiritAttributes;
import com.xie.smfs.item.GoldenContainerItem;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.Identifier;

public final class FragmentContainment {
    private static final String PIECE = "SmfsAddonContainedFragment";
    private static final String PERCENT = "SmfsAddonFragmentPercent";
    private static final String UNITS = "SmfsAddonFragmentUnits";
    private static final String STATS = "SmfsAddonFragmentStats";

    private FragmentContainment() {
    }

    public static boolean contain(ItemStack box, GhostFragmentEntity fragment) {
        if (GoldenContainerItem.hasGhost(box) || !fragment.isAlive() || !GhostCut.isFragment(fragment.units())) return false;
        String source = fragment.appearance().getString("Type");
        if (source.isEmpty()) return false;
        NbtCompound contained = new NbtCompound();
        contained.putString("id", source);
        contained.put(PIECE, fragment.writeNbt(new NbtCompound()));
        NbtCompound tag = box.getOrCreateNbt();
        tag.put(GoldenContainerItem.GHOST_NBT_KEY, contained);
        tag.putBoolean(GoldenContainerItem.HAS_GHOST_NBT_KEY, true);
        tag.putBoolean("IsHeavy", true);
        fragment.discard();
        return true;
    }

    public static boolean isFragmentBox(NbtCompound tag) {
        return tag != null && tag.getCompound(GoldenContainerItem.GHOST_NBT_KEY).contains(PIECE, NbtElement.COMPOUND_TYPE);
    }

    public static boolean release(ItemStack box, PlayerEntity player, ServerWorld world) {
        NbtCompound tag = box.getNbt();
        if (!isFragmentBox(tag) || !GoldenContainerItem.hasGhost(box)) return false;
        NbtCompound piece = tag.getCompound(GoldenContainerItem.GHOST_NBT_KEY).getCompound(PIECE);
        if (!piece.containsUuid("UUID") || world.getEntity(piece.getUuid("UUID")) != null) return false;
        GhostFragmentEntity fragment = SmfsAddon.GHOST_FRAGMENT.create(world);
        if (fragment == null) return false;
        fragment.readNbt(piece.copy());
        Vec3d forward = Vec3d.fromPolar(0, player.getYaw());
        Vec3d side = new Vec3d(forward.z, 0, -forward.x);
        Vec3d origin = player.getPos();
        for (Vec3d direction : new Vec3d[] {forward, side, side.negate(), forward.negate()}) {
            for (int rise = 0; rise <= 1; rise++) {
                Vec3d pos = origin.add(direction.multiply(1.6)).add(0, rise, 0);
                fragment.refreshPositionAndAngles(pos.x, pos.y, pos.z, player.getYaw(), 0);
                fragment.setVelocity(Vec3d.ZERO);
                if (!world.isSpaceEmpty(fragment, fragment.getBoundingBox())) continue;
                if (!world.spawnEntity(fragment)) return false;
                tag.remove(GoldenContainerItem.GHOST_NBT_KEY);
                tag.remove(GoldenContainerItem.HAS_GHOST_NBT_KEY);
                tag.remove("IsHeavy");
                return true;
            }
        }
        return false;
    }

    public static int units(ItemStack stack) {
        if (!stack.hasNbt()) return GhostCut.WHOLE;
        NbtCompound tag = stack.getNbt();
        int units = tag.contains(UNITS) ? tag.getInt(UNITS) : GhostCut.legacyUnits(tag.getInt(PERCENT));
        return GhostCut.isFragment(units) ? units : GhostCut.WHOLE;
    }

    public static boolean isFragment(ItemStack stack) {
        return units(stack) < GhostCut.WHOLE;
    }

    public static float fraction(ItemStack stack) {
        return units(stack) / (float) GhostCut.WHOLE;
    }

    public static int boxedUnits(NbtCompound tag) {
        return isFragmentBox(tag) ? GhostCut.appearanceUnits(piece(tag).getCompound("Fragment")) : GhostCut.WHOLE;
    }

    public static ItemStack fallbackTamed(NbtCompound tag) {
        NbtCompound fragment = piece(tag);
        ItemStack item = new ItemStack(SmfsAddon.TAMED_FRAGMENT);
        Identifier source = Identifier.tryParse(fragment.getCompound("Fragment").getString("Type"));
        Registries.ENTITY_TYPE.getOrEmpty(source).ifPresent(type -> item.setCustomName(type.getName()));
        NbtCompound stats = new NbtCompound();
        stats.putInt("MaxSpiritualStrength", fragment.getInt("MaxSpiritualStrength"));
        stats.putInt("SpiritualResistance", fragment.getInt("SpiritualResistance"));
        stats.putInt("SpiritualDamage", fragment.getInt("SpiritualDamage"));
        item.getOrCreateNbt().put(STATS, stats);
        return item;
    }

    public static float slotBonus(ItemStack stack, EntityAttribute attribute, float amount) {
        if (stack.isOf(SmfsAddon.TAMED_FRAGMENT) && stack.hasNbt()) {
            NbtCompound stats = stack.getNbt().getCompound(STATS);
            if (attribute == SpiritAttributes.MAX_SPIRIT) return amount * stats.getInt("MaxSpiritualStrength");
            if (attribute == SpiritAttributes.SPIRIT_RESISTANCE) return amount * stats.getInt("SpiritualResistance");
            if (attribute == SpiritAttributes.SPIRIT_DAMAGE) return amount * stats.getInt("SpiritualDamage");
            return 0;
        }
        return amount * fraction(stack);
    }

    private static NbtCompound piece(NbtCompound tag) {
        return tag.getCompound(GoldenContainerItem.GHOST_NBT_KEY).getCompound(PIECE);
    }

    public static void markTamed(ItemStack stack, int units) {
        if (stack.isEmpty() || !GhostCut.isFragment(units)) return;
        Text name = stack.getName();
        stack.getOrCreateNbt().putInt(UNITS, units);
        stack.removeSubNbt(PERCENT);
        stack.setCustomName(Text.translatableWithFallback("item.smfsaddon.fragment.tamed", "%s (%s%% fragment)",
                name, GhostCut.percentText(units)));
    }
}
