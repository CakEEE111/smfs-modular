package com.example.smfsaddon.mixin;

import com.example.smfsaddon.dismember.GhostDismemberment;
import com.example.smfsaddon.dismember.SpearCutSettings;
import com.xie.smfs.Smfs;
import com.xie.smfs.entity.GhostEntity;
import com.xie.smfs.item.FissuredSpearPurpleItem;
import com.xie.smfs.item.WishSpearItem;
import com.xie.smfs.network.packets.common.c2s.SpearRemoteAttackC2SPacket;
import com.xie.smfs.util.TargetingUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SpearRemoteAttackC2SPacket.class, remap = false)
public abstract class WishSpearRemoteAttackMixin {
    @Inject(method = "lambda$registerServer$0", at = @At("HEAD"), cancellable = true)
    private static void smfsaddon$wishForMedium(ServerPlayerEntity player, int targetId, CallbackInfo info) {
        ItemStack stack = player.getMainHandStack();
        ServerWorld world = player.getServerWorld();
        if (!(stack.getItem() instanceof WishSpearItem spear)
                || !FissuredSpearPurpleItem.MODE_WISH.equals(FissuredSpearPurpleItem.getThrowMode(stack))
                || !FissuredSpearPurpleItem.WISH_PRESET_REMOTE_ATTACK.equals(FissuredSpearPurpleItem.getWishPreset(stack))
                || !(world.getEntityById(targetId) instanceof LivingEntity target)
                || !GhostDismemberment.supports(target)) {
            return;
        }
        if (!target.isAlive() || world.getRegistryKey().equals(Smfs.GHOST_DREAM_DIMENSION)
                || player.isSpectator() || player.getItemCooldownManager().isCoolingDown(spear)
                || !smfsaddon$hasClearAim(player, target)) {
            info.cancel();
            return;
        }
        if (!(target instanceof GhostEntity)) return;
        info.cancel();
        SpearCutSettings.withWeapon(stack,
                () -> ((SpearMediumAttackInvoker) spear).smfsaddon$performMediumAttack(world, player, target));
        player.getItemCooldownManager().set(spear, 100);
        if (FissuredSpearPurpleItem.isShowWishText(stack)) {
            player.sendMessage(Text.translatableWithFallback("message.smfsaddon.wish_spear.remote_attack",
                    "I say this strike shall hit the creature before me.").formatted(Formatting.GOLD), false);
        }
    }

    @Redirect(method = "lambda$registerServer$0", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/LivingEntity;damage(Lnet/minecraft/entity/damage/DamageSource;F)Z"))
    private static boolean smfsaddon$wishCutLivingHost(LivingEntity target, DamageSource source, float amount,
                                                  ServerPlayerEntity player, int targetId) {
        ItemStack stack = player.getMainHandStack();
        return stack.getItem() instanceof WishSpearItem
                ? GhostDismemberment.damageAndCut(target, source, amount, player, stack) : target.damage(source, amount);
    }

    @Unique
    private static boolean smfsaddon$hasClearAim(ServerPlayerEntity player, LivingEntity target) {
        if (player.squaredDistanceTo(target) < 16.0) {
            return false;
        }
        Vec3d eyes = player.getEyePos();
        Vec3d view = Vec3d.fromPolar(player.getPitch(), player.getYaw());
        EntityHitResult aim = TargetingUtil.projectileRaycast(player, eyes, view, 64.0, 1.0);
        return aim != null && aim.getEntity() == target && player.getWorld().raycast(new RaycastContext(eyes,
                aim.getPos(), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player))
                .getType() != HitResult.Type.BLOCK;
    }
}
