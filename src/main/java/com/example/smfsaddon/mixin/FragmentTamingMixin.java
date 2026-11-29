package com.example.smfsaddon.mixin;

import com.example.smfsaddon.dismember.FragmentContainment;
import com.example.smfsaddon.item.TamedFragmentItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.xie.smfs.event.screen.GhostTamingScreenHandler;
import com.xie.smfs.common.events.PlayerEvents;
import com.xie.smfs.registry.ModItems;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = GhostTamingScreenHandler.class, remap = false)
public abstract class FragmentTamingMixin {
    @WrapOperation(method = "handleNormalGhostTaming", at = @At(value = "INVOKE",
            target = "Lcom/xie/smfs/util/GhostUtils;createTamedItem"), remap = false)
    private ItemStack smfsaddon$retainFragmentRatio(String type, NbtCompound tag, Operation<ItemStack> original) {
        ItemStack item = original.call(type, tag);
        if (!FragmentContainment.isFragmentBox(tag)) return item;
        if (item.isEmpty() || item.isOf(ModItems.CONTROL_SLOT)) item = FragmentContainment.fallbackTamed(tag);
        FragmentContainment.markTamed(item, FragmentContainment.boxedPercent(tag));
        return item;
    }

    @WrapOperation(method = "handleNormalGhostTaming", at = @At(value = "INVOKE",
            target = "Lcom/xie/smfs/common/events/PlayerEvents;hasGhostType"))
    private boolean smfsaddon$checkFallbackSlot(PlayerEntity player, String type, Operation<Boolean> original,
                                                @Local(argsOnly = true) NbtCompound tag) {
        if (original.call(player, type)) return true;
        return FragmentContainment.isFragmentBox(tag) && PlayerEvents.hasGhostType(player, TamedFragmentItem.TYPE)
                && !com.xie.smfs.util.GhostUtils.getAllGhostTypes().contains(type);
    }

    @WrapOperation(method = "handleNormalGhostTaming", at = @At(value = "INVOKE",
            target = "Lcom/xie/smfs/event/screen/GhostTamingScreenHandler;tryLockGhostAfterTaming"), remap = false)
    private void smfsaddon$skipFragmentLock(PlayerEntity player, String type, Operation<Void> original,
                                             @Local(argsOnly = true) NbtCompound tag) {
        if (!FragmentContainment.isFragmentBox(tag)) original.call(player, type);
    }

    @Inject(method = "handleTamingFailure", at = @At("HEAD"), cancellable = true)
    private void smfsaddon$releaseOnFailure(PlayerEntity player, ItemStack box, NbtCompound tag,
                                             CallbackInfoReturnable<Boolean> callback) {
        if (!FragmentContainment.isFragmentBox(tag)) return;
        if (player instanceof ServerPlayerEntity serverPlayer) {
            if (FragmentContainment.release(box, player, serverPlayer.getServerWorld())) {
                serverPlayer.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 200, 2));
                serverPlayer.sendMessage(Text.translatableWithFallback("message.smfsaddon.fragment.tame_failed",
                        "驾驭失败，灵异拼图逃出了黄金盒！"), false);
                serverPlayer.closeHandledScreen();
            } else {
                serverPlayer.sendMessage(Text.translatableWithFallback("message.smfsaddon.fragment.no_space",
                        "附近没有地方放出这块拼图。"), true);
            }
        }
        callback.setReturnValue(false);
    }
}
