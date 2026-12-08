package com.example.smfsaddon.mixin;

import com.xie.smfs.entity.GhostEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = GhostEntity.class, remap = false)
public interface GhostAttackInvoker {
    @Invoker("executeAttack")
    void smfsaddon$executePlayerAttack(PlayerEntity player);
}
