package com.example.smfsaddon.mixin;

import com.example.smfsaddon.dismember.FragmentContainment;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.xie.smfs.common.events.PlayerEvents;
import com.xie.smfs.effect.SpiritAttributes;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PlayerEvents.class, remap = false)
public abstract class FragmentSlotAttributesMixin {
    @WrapOperation(method = {"setGhostSlotData", "recalculateSpiritAttributesForSlot", "recalculateAllSpiritAttributesFromSlots"},
            at = @At(value = "INVOKE", target = "Lcom/xie/smfs/common/events/PlayerEvents;addSpiritAttribute"), remap = false)
    private static void smfsaddon$scaleSlotGain(PlayerEntity player, EntityAttribute attribute, float amount,
                                                Operation<Void> original, @Local ItemStack item) {
        float ratio = FragmentContainment.fraction(item);
        if (ratio == 1.0F || !smfsaddon$adjustBonus(player, attribute, FragmentContainment.slotBonus(item, attribute, amount))) {
            original.call(player, attribute, amount);
        }
    }

    @WrapOperation(method = "clearGhostSlot", at = @At(value = "INVOKE",
            target = "Lcom/xie/smfs/common/events/PlayerEvents;subtractSpiritAttributeValue"), remap = false)
    private static void smfsaddon$scaleSlotRemoval(PlayerEntity player, EntityAttribute attribute, float amount,
                                                   Operation<Void> original, @Local ItemStack item) {
        float ratio = FragmentContainment.fraction(item);
        if (ratio == 1.0F || !smfsaddon$adjustBonus(player, attribute, -FragmentContainment.slotBonus(item, attribute, amount))) {
            original.call(player, attribute, amount);
        }
    }

    @Inject(method = "recalculateSpiritAttributesForSlot", at = @At("RETURN"))
    private static void smfsaddon$saveFragmentUpgrade(PlayerEntity player, int slot, int oldLevel, int newLevel,
                                                      CallbackInfo callback) {
        if (oldLevel != newLevel && FragmentContainment.percent(PlayerEvents.getGhostSlotItem(player, slot)) < 100) {
            PlayerEvents.saveDataToPlayer(player, PlayerEvents.getCachedData(player));
        }
    }

    @Unique
    private static boolean smfsaddon$adjustBonus(PlayerEntity player, EntityAttribute attribute, float amount) {
        String key;
        if (attribute == SpiritAttributes.SPIRIT_RESISTANCE) key = "spiritResistance";
        else if (attribute == SpiritAttributes.SPIRIT_DAMAGE) key = "spiritDamage";
        else if (attribute == SpiritAttributes.MAX_SPIRIT) key = "maxSpirit";
        else if (attribute == SpiritAttributes.REVIVAL_FACTOR) key = "revivalFactor";
        else if (attribute == SpiritAttributes.MAX_SANITY) key = "maxSanity";
        else return false;

        NbtCompound data = PlayerEvents.getCachedData(player);
        double current = data.contains(key) ? data.getDouble(key) : attribute.getDefaultValue();
        double total = Math.max(0.0, current + amount);
        data.putDouble(key, total);
        var instance = player.getAttributeInstance(attribute);
        if (instance != null) instance.setBaseValue(total);
        return true;
    }
}
