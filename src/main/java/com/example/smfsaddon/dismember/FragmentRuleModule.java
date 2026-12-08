package com.example.smfsaddon.dismember;

import com.example.smfsaddon.entity.GhostFragmentEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.function.BooleanSupplier;

public interface FragmentRuleModule {
    default double nativeRange(double sourceRange) {
        return sourceRange;
    }

    default Goal createGoal(GhostFragmentEntity fragment, BooleanSupplier enabled) {
        return null;
    }

    default void beforeScan(GhostFragmentEntity fragment, ServerWorld world) {
    }

    default boolean matches(GhostFragmentEntity fragment, PlayerEntity player) {
        return false;
    }

    default boolean matchesLiving(GhostFragmentEntity fragment, LivingEntity target) {
        return false;
    }

    default boolean strikeOnNativeMatch(GhostFragmentEntity fragment, PlayerEntity player) {
        return false;
    }

    default boolean useDirectNativeAttack() {
        return false;
    }

    default boolean attackedBy(GhostFragmentEntity fragment, PlayerEntity player) {
        return false;
    }

    default boolean strikePlayer(GhostFragmentEntity fragment, PlayerEntity player) {
        return false;
    }

    default void reset() {
    }
}
