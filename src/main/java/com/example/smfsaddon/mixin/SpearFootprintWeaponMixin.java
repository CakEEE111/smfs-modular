package com.example.smfsaddon.mixin;

import com.example.smfsaddon.dismember.SpearCutSettings;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xie.smfs.item.FissuredSpearPurpleItem;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FissuredSpearPurpleItem.class, remap = false)
public abstract class SpearFootprintWeaponMixin {
    @WrapOperation(method = "tryFootprintSkill", at = @At(value = "INVOKE", target =
            "Lcom/xie/smfs/item/FissuredSpearPurpleItem;performMediumAttack"))
    private void smfsaddon$withWeapon(FissuredSpearPurpleItem spear, World world, PlayerEntity player, LivingEntity target,
                                    Operation<Void> original, PlayerEntity user, ItemStack stack) {
        SpearCutSettings.withWeapon(stack, () -> original.call(spear, world, player, target));
    }
}
