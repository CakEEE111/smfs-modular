package com.example.smfsaddon.dismember;

import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.xie.smfs.block.entity.FootprintBlockEntity;
import com.xie.smfs.registry.ModBlocks;
import com.xie.smfs.registry.ModSounds;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.function.BooleanSupplier;

final class FragmentFootprintRule implements FragmentRuleModule {
    @Override
    public Goal createGoal(GhostFragmentEntity fragment, BooleanSupplier enabled) {
        return new Goal() {
            private PlayerEntity tracked;
            private long attackAt;

            @Override
            public boolean canStart() {
                return enabled.getAsBoolean();
            }

            @Override
            public void stop() {
                tracked = null;
            }

            @Override
            public void tick() {
                ServerWorld world = (ServerWorld) fragment.getWorld();
                if (tracked != null) {
                    if (world.getTime() >= attackAt) {
                        if (tracked.getWorld() == world) FragmentRuleModules.strike(fragment, tracked, fragment.getSpiritualDamage());
                        tracked = null;
                    }
                    return;
                }
                if (fragment.age % 10 < 2) {
                    for (PlayerEntity player : world.getPlayers()) {
                        if (fragment.squaredDistanceTo(player) <= 30 * 30 && fragment.canTarget(player)) markFootprint(world, player);
                    }
                }
                BlockPos feet = fragment.getBlockPos();
                if (world.getBlockEntity(feet) instanceof FootprintBlockEntity footprint
                        && footprint.getTargetEntity(world) instanceof PlayerEntity player && fragment.canTarget(player)) {
                    world.breakBlock(feet, false, fragment);
                    tracked = player;
                    attackAt = world.getTime() + 20;
                    fragment.playSound(ModSounds.SWING_ATTACK_SOUND, 1.0F, 1.0F);
                }
            }
        };
    }

    private static void markFootprint(ServerWorld world, PlayerEntity player) {
        BlockPos feet = player.getBlockPos();
        BlockPos floor = feet.down();
        if (world.isAir(feet) && world.getBlockState(floor).isOf(ModBlocks.UNBREAKABLE_RED_WOOL)
                && world.getBlockState(floor).isSideSolidFullSquare(world, floor, Direction.UP)) {
            world.setBlockState(feet, ModBlocks.FOOTPRINT.getDefaultState());
            if (world.getBlockEntity(feet) instanceof FootprintBlockEntity footprint) {
                footprint.setEntityUUID(player.getUuidAsString());
                footprint.setDecayTime(3600);
            }
        }
    }
}
