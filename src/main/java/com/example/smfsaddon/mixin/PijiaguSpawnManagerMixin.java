package com.example.smfsaddon.mixin;

import com.example.smfsaddon.SmfsAddon;
import com.xie.smfs.manager.GhostSpawnManager;
import net.minecraft.entity.EntityType;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = GhostSpawnManager.class, remap = false)
public abstract class PijiaguSpawnManagerMixin {
    @Inject(method = {"canSpawnGhostInOverworld", "canSpawnGhostInSpiritRealm"}, at = @At("HEAD"), cancellable = true)
    private static void smfsaddon$checkPijiaguSpawning(ServerWorld world, EntityType<?> ghostType, CallbackInfoReturnable<Boolean> callback) {
        if ((ghostType == SmfsAddon.PIJIAGU_SKIN || ghostType == SmfsAddon.PIJIAGU_BONE)
                && !world.getGameRules().getBoolean(SmfsAddon.DO_PIJIAGU_SPAWNING)) {
            callback.setReturnValue(false);
        }
    }
}
