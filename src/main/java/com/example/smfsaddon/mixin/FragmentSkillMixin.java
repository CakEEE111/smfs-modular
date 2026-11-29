package com.example.smfsaddon.mixin;

import com.example.smfsaddon.dismember.FragmentAbilities;
import com.example.smfsaddon.dismember.FragmentContainment;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xie.smfs.common.events.PlayerEvents;
import com.xie.smfs.entity.other.GhostSlaveEntity;
import com.xie.smfs.manager.GhostDomainManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Desc;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GhostDomainManager.class, remap = false)
public abstract class FragmentSkillMixin {
    @ModifyReturnValue(method = "getDomainRadius", at = @At("RETURN"))
    private static int smfsaddon$scaleRadius(int radius, PlayerEntity player, int level) {
        float ratio = FragmentAbilities.mainFraction(player);
        return ratio < 1.0F ? Math.max(1, Math.round(radius * ratio)) : radius;
    }

    @ModifyReturnValue(method = "getEffectiveSkillLevel", at = @At("RETURN"))
    private static int smfsaddon$scaleSkillTier(int level, PlayerEntity player, int rawLevel) {
        return FragmentAbilities.skillLevel(level, FragmentAbilities.mainFraction(player));
    }

    @WrapOperation(method = {"getGhostEyeLevel", "getGhostFireLevel", "getFogGhostLevel", "getBlockGhostLevel",
            "getFoodGhostLevel", "getQiaomenGhostLevel", "getVillagerGhostLevel", "getGhostWindLevel",
            "getGhostOfficerLevel", "getGhostSmokeLevel"}, at = @At(value = "INVOKE",
            target = "Lcom/xie/smfs/common/events/PlayerEvents;getGhostSlotLevel"))
    private static int smfsaddon$scaleDomainTier(PlayerEntity player, int slot, Operation<Integer> original) {
        return FragmentAbilities.skillLevel(original.call(player, slot),
                FragmentContainment.fraction(PlayerEvents.getGhostSlotItem(player, slot)));
    }

    @ModifyVariable(target = @Desc(value = "executeSkillSpiritAttack", args = {ServerPlayerEntity.class, LivingEntity.class, float.class}),
            at = @At("HEAD"), argsOnly = true)
    private static float smfsaddon$scaleSkillDamage(float damage, ServerPlayerEntity player, LivingEntity target) {
        return damage * FragmentAbilities.mainFraction(player);
    }

    @ModifyVariable(method = "setSkillCooldown", at = @At("HEAD"), argsOnly = true)
    private static int smfsaddon$scaleSkillFrequency(int ticks, PlayerEntity player, String key, int baseTicks) {
        float ratio = FragmentAbilities.mainFraction(player);
        return ratio < 1.0F ? (int) Math.ceil(ticks / ratio) : ticks;
    }

    @WrapOperation(method = "checkAndSetJSkillCooldown", at = @At(value = "INVOKE",
            target = "Lcom/xie/smfs/common/events/PlayerEvents;isGhostChildFused"))
    private static boolean smfsaddon$keepFragmentCooldown(PlayerEntity player, Operation<Boolean> original) {
        return FragmentAbilities.mainFraction(player) == 1.0F && original.call(player);
    }

    @WrapOperation(method = {"markEntities", "markEntity", "handleScapegoatGhostSkill", "handlePlagueGhostJSkill", "handleGhostShadowHeadGSkill"},
            at = @At(value = "INVOKE", remap = true,
                    target = "Lnet/minecraft/entity/LivingEntity;addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;)Z"))
    private static boolean smfsaddon$scaleTargetEffect(LivingEntity target, StatusEffectInstance effect,
                                                       Operation<Boolean> original, PlayerEntity player) {
        return original.call(target, FragmentAbilities.scaleEffect(effect, FragmentAbilities.mainFraction(player)));
    }

    @WrapOperation(method = {"addStrengthBuffToGhostSlave", "addSpeedBuffToGhostSlave"},
            at = @At(value = "INVOKE", remap = true,
                    target = "Lcom/xie/smfs/entity/other/GhostSlaveEntity;addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;)Z"))
    private static boolean smfsaddon$scaleSlaveBuff(GhostSlaveEntity target, StatusEffectInstance effect,
                                                   Operation<Boolean> original, GhostSlaveEntity slave, PlayerEntity player) {
        return original.call(target, FragmentAbilities.scaleEffect(effect, FragmentAbilities.fraction(player, "villager_ghost")));
    }

    @WrapOperation(method = "handleWishGhostNSkill*", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/LivingEntity;addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;)Z"))
    private static boolean smfsaddon$scaleWishSilence(LivingEntity target, StatusEffectInstance effect, Operation<Boolean> original,
                                                     PlayerEntity player, boolean showMessage) {
        return original.call(target, FragmentAbilities.scaleEffect(effect, FragmentAbilities.fraction(player, "wish_ghost")));
    }

    @WrapOperation(method = "handleWishGhostGSkill*", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/server/network/ServerPlayerEntity;addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;)Z"))
    private static boolean smfsaddon$scaleWishBuff(ServerPlayerEntity target, StatusEffectInstance effect, Operation<Boolean> original) {
        return original.call(target, FragmentAbilities.scaleEffect(effect, FragmentAbilities.fraction(target, "wish_ghost")));
    }

    @WrapOperation(method = "handleWishGhostJSkill*", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/server/network/ServerPlayerEntity;setHealth(F)V", ordinal = 1))
    private static void smfsaddon$scaleWishHealing(ServerPlayerEntity player, float health, Operation<Void> original) {
        float ratio = FragmentAbilities.fraction(player, "wish_ghost");
        if (ratio < 1.0F) health = player.getHealth() + (player.getMaxHealth() - player.getHealth()) * ratio;
        original.call(player, health);
    }

    @WrapOperation(method = "handleWishGhostVSkill*", at = @At(value = "INVOKE",
            target = "Lcom/xie/smfs/manager/GhostDomainManager;findSafePosition"))
    private static BlockPos smfsaddon$scaleWishEscape(ServerPlayerEntity player, int radius, Operation<BlockPos> original) {
        return original.call(player, Math.max(1, Math.round(radius * FragmentAbilities.fraction(player, "wish_ghost"))));
    }

    @Inject(method = "handleLostGhostRestart", at = @At("HEAD"), cancellable = true)
    private static void smfsaddon$requireFullLostGhost(PlayerEntity player, CallbackInfo callback) {
        smfsaddon$requireFullGhost(player, "lost_ghost", callback);
    }

    @Inject(method = "handleGhostOfficerRestart", at = @At("HEAD"), cancellable = true)
    private static void smfsaddon$requireFullGhostOfficer(PlayerEntity player, CallbackInfo callback) {
        smfsaddon$requireFullGhost(player, "ghost_officer", callback);
    }

    private static void smfsaddon$requireFullGhost(PlayerEntity player, String type, CallbackInfo callback) {
        if (FragmentAbilities.fraction(player, type) == 1.0F) return;
        player.sendMessage(Text.translatableWithFallback("message.smfsaddon.fragment.restart",
                "重启需要完整的厉鬼。"), true);
        callback.cancel();
    }
}
