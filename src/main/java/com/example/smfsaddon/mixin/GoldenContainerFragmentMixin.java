package com.example.smfsaddon.mixin;

import com.example.smfsaddon.dismember.FragmentContainment;
import com.example.smfsaddon.dismember.GhostCut;
import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.xie.smfs.item.GoldenContainerItem;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(GoldenContainerItem.class)
public abstract class GoldenContainerFragmentMixin {
    @Inject(method = "useOnEntity", at = @At("HEAD"), cancellable = true)
    private void smfsaddon$containFragment(ItemStack box, PlayerEntity player, LivingEntity entity, Hand hand,
                                            CallbackInfoReturnable<ActionResult> callback) {
        if (!(entity instanceof GhostFragmentEntity fragment)) return;
        if (GoldenContainerItem.hasGhost(box)) {
            callback.setReturnValue(ActionResult.FAIL);
        } else if (player.getWorld().isClient()) {
            callback.setReturnValue(ActionResult.SUCCESS);
        } else if (FragmentContainment.contain(box, fragment)) {
            player.getInventory().markDirty();
            player.sendMessage(Text.translatableWithFallback("message.smfsaddon.fragment.contained", "已关押这块灵异拼图。"), true);
            player.getWorld().playSound(null, player.getBlockPos(), SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE,
                    SoundCategory.PLAYERS, 0.8F, 1.0F);
            callback.setReturnValue(ActionResult.CONSUME);
        } else {
            callback.setReturnValue(ActionResult.FAIL);
        }
    }

    @Inject(method = "releaseGhost", at = @At("HEAD"), cancellable = true, remap = false)
    private void smfsaddon$releaseFragment(ItemStack box, PlayerEntity player, World world, CallbackInfo callback) {
        if (!FragmentContainment.isFragmentBox(box.getNbt())) return;
        if (world instanceof ServerWorld serverWorld && FragmentContainment.release(box, player, serverWorld)) {
            player.getInventory().markDirty();
        } else {
            player.sendMessage(Text.translatableWithFallback("message.smfsaddon.fragment.no_space", "附近没有地方放出这块拼图。"), true);
        }
        callback.cancel();
    }

    @Inject(method = "appendTooltip", at = @At("TAIL"))
    private void smfsaddon$showFragmentPercent(ItemStack stack, World world, List<Text> tooltip,
                                                TooltipContext context, CallbackInfo callback) {
        if (!FragmentContainment.isFragmentBox(stack.getNbt())) return;
        tooltip.add(Text.translatableWithFallback("item.smfsaddon.fragment.percent", "灵异拼图完整度：%s%%",
                GhostCut.percentText(FragmentContainment.boxedUnits(stack.getNbt()))));
    }
}
