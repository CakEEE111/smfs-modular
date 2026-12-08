package com.example.smfsaddon.mixin;

import com.example.smfsaddon.dismember.GhostDismemberment;
import com.example.smfsaddon.dismember.SpearCutSettings;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.xie.smfs.entity.GhostEntity;
import com.xie.smfs.item.FissuredSpearPurpleItem;
import com.xie.smfs.item.RustyFirewoodKnifeItem;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {FissuredSpearPurpleItem.class, RustyFirewoodKnifeItem.class}, remap = false)
public abstract class SpearMediumAttackMixin {
    @Inject(method = "performMediumAttack", at = @At("HEAD"), cancellable = true)
    private void smfsaddon$cutLowSpiritGhost(World world, PlayerEntity player, LivingEntity target, CallbackInfo info) {
        if (target instanceof GhostEntity ghost && ghost.getMaxSpiritualStrength() < 1000) {
            NbtCompound original = GhostDismemberment.snapshot(ghost);
            if (original != null && GhostDismemberment.afterMediumAttack(ghost, player, original,
                    SpearCutSettings.mediumWeapon((Item) (Object) this))) info.cancel();
        }
    }

    @Inject(method = "performMediumAttack", at = @At(value = "INVOKE",
            target = "Lcom/xie/smfs/entity/GhostEntity;setMaxSpiritualStrength(I)V"))
    private void smfsaddon$rememberBeforeCut(World world, PlayerEntity player, LivingEntity target, CallbackInfo info,
                                             @Share("fragmentOrigin") LocalRef<NbtCompound> origin) {
        origin.set(GhostDismemberment.snapshot(target));
    }

    @Inject(method = "performMediumAttack", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcom/xie/smfs/entity/GhostEntity;setSpiritualStrength(I)V"))
    private void smfsaddon$afterMediumCut(World world, PlayerEntity player, LivingEntity target, CallbackInfo info,
                                         @Share("fragmentOrigin") LocalRef<NbtCompound> origin) {
        if (target instanceof GhostEntity ghost) {
            GhostDismemberment.afterMediumAttack(ghost, player, origin.get(), SpearCutSettings.mediumWeapon((Item) (Object) this));
        }
    }

    @Redirect(method = "performMediumAttack", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/LivingEntity;damage(Lnet/minecraft/entity/damage/DamageSource;F)Z"))
    private boolean smfsaddon$cutLivingHost(LivingEntity target, DamageSource source, float amount,
                                           World world, PlayerEntity player, LivingEntity originalTarget) {
        return GhostDismemberment.damageAndCut(target, source, amount, player, SpearCutSettings.mediumWeapon((Item) (Object) this));
    }
}
