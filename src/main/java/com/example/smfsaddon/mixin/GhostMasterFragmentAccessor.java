package com.example.smfsaddon.mixin;

import com.xie.smfs.entity.GhostMasterEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = GhostMasterEntity.class, remap = false)
public interface GhostMasterFragmentAccessor {
    @Accessor("shouldAttackPlayers")
    boolean smfsaddon$attacksPlayers();
}
