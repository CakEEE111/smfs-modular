package com.example.smfsaddon.dismember;

import com.example.smfsaddon.skill.FusedGhostIndex;
import com.xie.smfs.common.events.PlayerEvents;
import com.xie.smfs.item.BaseGhostEyeItem;
import com.xie.smfs.manager.GhostDomainManager;
import com.xie.smfs.manager.MainGhostManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

public final class FragmentAbilities {
    private static final ThreadLocal<PlayerEntity> FIST_ATTACKER = new ThreadLocal<>();

    private FragmentAbilities() {
    }

    public static float mainFraction(PlayerEntity player) {
        ItemStack stack = PlayerEvents.getGhostSlotItem(player, MainGhostManager.getMainGhostSlot(player));
        float ratio = FragmentContainment.fraction(stack);
        if (ratio == 1.0F || !(stack.getItem() instanceof BaseGhostEyeItem eye)) return 1.0F;
        return hasFullAbilitySource(player, eye.getGhostType()) ? 1.0F : ratio;
    }

    public static float fraction(PlayerEntity player, String type) {
        if (hasFullAbilitySource(player, type)) return 1.0F;
        for (int slot = 0; slot < PlayerEvents.GHOST_SLOT_COUNT; slot++) {
            ItemStack stack = PlayerEvents.getGhostSlotItem(player, slot);
            if (stack.getItem() instanceof BaseGhostEyeItem eye && type.equals(eye.getGhostType())) {
                return FragmentContainment.fraction(stack);
            }
        }
        return 1.0F;
    }

    public static int skillLevel(int level, float ratio) {
        return ratio == 1.0F || level <= 0 ? level : Math.max(1, (int) Math.floor(level * ratio));
    }

    public static StatusEffectInstance scaleEffect(StatusEffectInstance effect, float ratio) {
        return scaleEffect(effect, ratio, effect.getDuration());
    }

    public static StatusEffectInstance scaleEffect(StatusEffectInstance effect, float ratio, int maxDuration) {
        if (ratio == 1.0F || effect.getDuration() <= 0) return effect;
        int duration = Math.max(1, Math.round(Math.min(effect.getDuration(), maxDuration) * ratio));
        return new StatusEffectInstance(effect.getEffectType(), duration, effect.getAmplifier(), effect.isAmbient(),
                effect.shouldShowParticles(), effect.shouldShowIcon());
    }

    public static boolean periodic(PlayerEntity player, String type, int interval) {
        int units = Math.round(fraction(player, type) * GhostCut.WHOLE);
        if (units == GhostCut.WHOLE) return true;
        long tick = Math.floorDiv(player.getWorld().getTime(), interval);
        return Math.floorMod(tick * units, GhostCut.WHOLE) < units;
    }

    public static void duringFistAttack(PlayerEntity player, Runnable attack) {
        PlayerEntity previous = FIST_ATTACKER.get();
        FIST_ATTACKER.set(player);
        try {
            attack.run();
        } finally {
            if (previous == null) FIST_ATTACKER.remove();
            else FIST_ATTACKER.set(previous);
        }
    }

    public static NbtCompound scaleFistAttributes(PlayerEntity player, NbtCompound data) {
        if (FIST_ATTACKER.get() != player) return data;
        float ratio = fraction(player, "ghost_fist");
        if (ratio < 1.0F) {
            for (String key : new String[] {"spiritDamage", "tempSpiritDamage"}) {
                if (data.contains(key)) data.putDouble(key, data.getDouble(key) * ratio);
            }
        }
        return data;
    }

    private static boolean hasFullAbilitySource(PlayerEntity player, String type) {
        return GhostDomainManager.isHoldingShardItem(player, type) || FusedGhostIndex.carried(player, type);
    }
}
