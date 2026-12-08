package com.example.smfsaddon.ghost.module;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.World;

import java.util.Map;
import java.util.WeakHashMap;

public final class PlayerJumpTracker {
    private final Map<PlayerEntity, Sample> samples = new WeakHashMap<>();

    public boolean sample(PlayerEntity player) {
        World world = player.getWorld();
        RegistryKey<World> dimension = world.getRegistryKey();
        long tick = world.getTime();
        Sample previous = samples.get(player);
        if (previous != null && previous.dimension() != dimension) previous = null;
        if (previous != null && previous.tick() == tick) return previous.jumped();

        boolean onGround = player.isOnGround();
        double height = player.getY();
        boolean jumped = previous != null && previous.tick() == tick - 1 && previous.onGround() && !onGround
                && (height - previous.height() > 0.1 || player.getVelocity().y > 0.1);
        samples.put(player, new Sample(dimension, tick, onGround, height, jumped));
        return jumped;
    }

    public void clear() {
        samples.clear();
    }

    private record Sample(RegistryKey<World> dimension, long tick, boolean onGround, double height, boolean jumped) {
    }
}
