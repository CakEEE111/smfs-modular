package com.example.smfsaddon.mixin;

import com.xie.smfs.item.FissuredSpearPurpleItem;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = FissuredSpearPurpleItem.class, remap = false)
public interface SpearMediumAttackInvoker {
    @Invoker("performMediumAttack")
    void smfsaddon$performMediumAttack(World world, PlayerEntity player, LivingEntity target);
}
