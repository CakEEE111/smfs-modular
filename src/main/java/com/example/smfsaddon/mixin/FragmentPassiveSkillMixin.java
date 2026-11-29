package com.example.smfsaddon.mixin;

import com.example.smfsaddon.dismember.FragmentAbilities;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.xie.smfs.common.events.PlayerEvents;
import com.xie.smfs.manager.GhostSkillManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GhostSkillManager.class, remap = false)
public abstract class FragmentPassiveSkillMixin {
    @WrapMethod(method = "handleGhostFistActiveSkill")
    private static void smfsaddon$runFistAttack(PlayerEntity player, LivingEntity target, Operation<Void> original) {
        FragmentAbilities.duringFistAttack(player, () -> original.call(player, target));
    }

    @WrapOperation(method = {"handleSkillDamageToPlayer", "handleSkillDamageToEntity"}, at = @At(value = "INVOKE",
            target = "Lcom/xie/smfs/common/events/PlayerEvents;getSpiritAttributes", ordinal = 0))
    private static NbtCompound smfsaddon$scaleFistDamage(PlayerEntity player, Operation<NbtCompound> original) {
        return FragmentAbilities.scaleFistAttributes(player, original.call(player));
    }

    @WrapOperation(method = "handleGhostFistActiveSkill", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/LivingEntity;takeKnockback(DDD)V"))
    private static void smfsaddon$scaleFistKnockback(LivingEntity target, double strength, double x, double z,
                                                     Operation<Void> original, PlayerEntity player) {
        original.call(target, strength * FragmentAbilities.fraction(player, "ghost_fist"), x, z);
    }

    @WrapOperation(method = "handleGhostFistPassiveSkill", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/LivingEntity;addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;)Z"))
    private static boolean smfsaddon$scaleFistSilence(LivingEntity target, StatusEffectInstance effect,
                                                      Operation<Boolean> original, PlayerEntity player) {
        return original.call(target, FragmentAbilities.scaleEffect(effect, FragmentAbilities.fraction(player, "ghost_fist")));
    }

    @WrapOperation(method = "handleGhostFistActiveSkill", at = @At(value = "INVOKE",
            target = "Lcom/xie/smfs/manager/GhostSkillManager;handleSkillDamageToEntity"))
    private static void smfsaddon$scaleFistFallbackDamage(ServerPlayerEntity player, LivingEntity target,
                                                         DamageSource source, float damage, Operation<Void> original) {
        original.call(player, target, source, damage * FragmentAbilities.fraction(player, "ghost_fist"));
    }

    @WrapOperation(method = "handleGhostFistActiveSkill", at = @At(value = "INVOKE",
            target = "Lcom/xie/smfs/manager/GhostSkillManager;handleSkillDamageToPlayer"))
    private static void smfsaddon$scaleFistPlayerDamage(ServerPlayerEntity player, ServerPlayerEntity target,
                                                       DamageSource source, float damage, Operation<Void> original) {
        original.call(player, target, source, damage * FragmentAbilities.fraction(player, "ghost_fist"));
    }

    @Inject(method = "handleCropGhostPassiveSkill", at = @At("HEAD"), cancellable = true)
    private static void smfsaddon$cropRate(PlayerEntity player, CallbackInfo callback) {
        if (!FragmentAbilities.periodic(player, "crop_ghost", 20)) callback.cancel();
    }

    @Inject(method = "handleVillagerGhostPassiveSkill", at = @At("HEAD"), cancellable = true)
    private static void smfsaddon$villageRate(PlayerEntity player, CallbackInfo callback) {
        if (!FragmentAbilities.periodic(player, "villager_ghost", 60)) callback.cancel();
    }

    @Inject(method = "handleClothesGhostPassiveSkill", at = @At("HEAD"), cancellable = true)
    private static void smfsaddon$repairRate(PlayerEntity player, CallbackInfo callback) {
        if (!FragmentAbilities.periodic(player, "clothes_ghost", 200)) callback.cancel();
    }

    @Inject(method = "handleBoxGhostPassiveSkill", at = @At("HEAD"), cancellable = true)
    private static void smfsaddon$boxRate(PlayerEntity player, CallbackInfo callback) {
        if (!FragmentAbilities.periodic(player, "box_ghost", 100)) callback.cancel();
    }

    @Inject(method = "handleLostGhostPassiveSkill", at = @At("HEAD"), cancellable = true)
    private static void smfsaddon$lostRate(PlayerEntity player, CallbackInfo callback) {
        if (!FragmentAbilities.periodic(player, "lost_ghost", 200)) callback.cancel();
    }

    @Inject(method = "handleGhostOfficerPassiveSkill", at = @At("HEAD"), cancellable = true)
    private static void smfsaddon$suppressionRate(PlayerEntity player, CallbackInfo callback) {
        if (!FragmentAbilities.periodic(player, "ghost_officer", 100)) callback.cancel();
    }

    @WrapOperation(method = "handleFoodGhostPassiveSkill", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/player/PlayerEntity;addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;)Z"))
    private static boolean smfsaddon$foodDuration(PlayerEntity player, StatusEffectInstance effect, Operation<Boolean> original) {
        return original.call(player, FragmentAbilities.scaleEffect(effect, FragmentAbilities.fraction(player, "food_ghost")));
    }

    @WrapOperation(method = "handleGhostPressurePassiveSkill", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/player/PlayerEntity;addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;)Z"))
    private static boolean smfsaddon$pressureDuration(PlayerEntity player, StatusEffectInstance effect, Operation<Boolean> original) {
        return original.call(player, FragmentAbilities.scaleEffect(effect, FragmentAbilities.fraction(player, "ghost_pressure")));
    }

    @WrapOperation(method = "handleShadowGhostPassiveSkill", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/player/PlayerEntity;addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;)Z"))
    private static boolean smfsaddon$shadowDuration(PlayerEntity player, StatusEffectInstance effect, Operation<Boolean> original) {
        float ratio = FragmentAbilities.fraction(player, "shadow_ghost");
        return original.call(player, FragmentAbilities.scaleEffect(effect, ratio, 40));
    }

    @WrapOperation(method = "handleGiantShadowGhostPassiveSkill", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/player/PlayerEntity;addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;)Z"))
    private static boolean smfsaddon$giantShadowDuration(PlayerEntity player, StatusEffectInstance effect, Operation<Boolean> original) {
        return original.call(player, FragmentAbilities.scaleEffect(effect, smfsaddon$giantShadowFraction(player)));
    }

    @ModifyVariable(method = "handleGiantShadowGhostAreaAttack", at = @At("HEAD"), argsOnly = true)
    private static double smfsaddon$giantShadowRadius(double radius, PlayerEntity player) {
        return radius * smfsaddon$giantShadowFraction(player);
    }

    private static float smfsaddon$giantShadowFraction(PlayerEntity player) {
        if (player == null) return 1.0F;
        return PlayerEvents.hasGhostType(player, "complete_shadow_ghost") ? FragmentAbilities.fraction(player, "complete_shadow_ghost")
                : FragmentAbilities.fraction(player, "giant_shadow_ghost");
    }

    @ModifyConstant(method = "handleMineralGhostPassiveSkill", constant = @Constant(intValue = 15))
    private static int smfsaddon$mineralRadius(int radius, PlayerEntity player) {
        return Math.round(radius * FragmentAbilities.fraction(player, "mineral_ghost"));
    }

    @WrapOperation(method = "addMarksToNearbyEntities", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/util/math/Box;expand(D)Lnet/minecraft/util/math/Box;"))
    private static Box smfsaddon$funeralRadius(Box area, double radius, Operation<Box> original, PlayerEntity player) {
        return original.call(area, radius * FragmentAbilities.fraction(player, "funeral_music_ghost"));
    }

    @WrapOperation(method = {"handleFuneralMusicGhostFirstSkill", "handleFuneralMusicGhostSecondSkill"}, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/player/PlayerEntity;addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;)Z"))
    private static boolean smfsaddon$funeralPurification(PlayerEntity player, StatusEffectInstance effect, Operation<Boolean> original) {
        return original.call(player, FragmentAbilities.scaleEffect(effect, FragmentAbilities.fraction(player, "funeral_music_ghost")));
    }

    @WrapOperation(method = "triggerAllMarks*", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/LivingEntity;addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;)Z"))
    private static boolean smfsaddon$funeralSilence(LivingEntity target, StatusEffectInstance effect, Operation<Boolean> original,
                                                   PlayerEntity player) {
        return original.call(target, FragmentAbilities.scaleEffect(effect, FragmentAbilities.fraction(player, "funeral_music_ghost")));
    }

    @WrapOperation(method = "handleSneakGhostActiveSkill", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/util/math/Box;expand(D)Lnet/minecraft/util/math/Box;"))
    private static Box smfsaddon$sneakRadius(Box area, double radius, Operation<Box> original, PlayerEntity player) {
        return original.call(area, radius * FragmentAbilities.fraction(player, "sneak_ghost"));
    }

    @WrapOperation(method = "handleClothesGhostActiveSkill", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/util/math/Box;expand(D)Lnet/minecraft/util/math/Box;"))
    private static Box smfsaddon$clothesRadius(Box area, double radius, Operation<Box> original, PlayerEntity player) {
        return original.call(area, radius * FragmentAbilities.fraction(player, "clothes_ghost"));
    }

    @WrapOperation(method = {"handlePuppetGhostActiveSkill", "handlePuppetGhostPassiveSkill"}, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/util/math/Box;expand(D)Lnet/minecraft/util/math/Box;"))
    private static Box smfsaddon$puppetRadius(Box area, double radius, Operation<Box> original, PlayerEntity player) {
        return original.call(area, radius * FragmentAbilities.fraction(player, "puppet_ghost"));
    }

    @WrapOperation(method = "handleSneakGhostPassiveSkill", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/nbt/NbtCompound;putDouble(Ljava/lang/String;D)V"))
    private static void smfsaddon$sneakBonus(NbtCompound data, String key, double amount, Operation<Void> original,
                                             PlayerEntity player) {
        original.call(data, key, amount * FragmentAbilities.fraction(player, "sneak_ghost"));
    }

    @WrapOperation(method = "handlePuppetGhostResistanceSkill", at = @At(value = "INVOKE",
            target = "Ljava/lang/Math;min(DD)D"))
    private static double smfsaddon$puppetBonus(double increased, double cap, Operation<Double> original, PlayerEntity player) {
        float ratio = FragmentAbilities.fraction(player, "puppet_ghost");
        return original.call(increased - 10.0 * (1.0F - ratio), cap * ratio);
    }
}
