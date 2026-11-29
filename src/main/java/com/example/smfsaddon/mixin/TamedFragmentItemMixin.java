package com.example.smfsaddon.mixin;

import com.example.smfsaddon.dismember.FragmentContainment;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.xie.smfs.item.BaseGhostEyeItem;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BaseGhostEyeItem.class)
public abstract class TamedFragmentItemMixin {
    @WrapOperation(method = "use", at = @At(value = "INVOKE", remap = false,
            target = "Lcom/xie/smfs/event/screen/GhostTamingScreenHandler;tryLockGhostAfterTaming"))
    private void smfsaddon$skipFragmentLock(PlayerEntity player, String type, Operation<Void> original,
                                             @Local(ordinal = 0) ItemStack stack) {
        if (FragmentContainment.percent(stack) == 100) original.call(player, type);
    }
}
