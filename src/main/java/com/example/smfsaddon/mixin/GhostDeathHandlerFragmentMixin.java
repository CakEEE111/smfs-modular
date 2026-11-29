package com.example.smfsaddon.mixin;

import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.xie.smfs.entity.GhostEntity;
import com.xie.smfs.event.GhostDeathHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GhostDeathHandler.class, remap = false)
public abstract class GhostDeathHandlerFragmentMixin {
    @Inject(method = "handleGhostUnload", at = @At("HEAD"))
    private static void smfsaddon$allowFragmentUnload(GhostEntity ghost, CallbackInfo callback) {
        if (ghost instanceof GhostFragmentEntity) GhostDeathHandler.markLegitimateRemoval(ghost);
    }
}
