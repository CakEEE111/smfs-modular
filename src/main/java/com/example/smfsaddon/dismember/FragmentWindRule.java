package com.example.smfsaddon.dismember;

import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.xie.smfs.registry.ModEffects;
import com.xie.smfs.registry.ModSounds;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

final class FragmentWindRule implements FragmentRuleModule {
    @Override
    public Goal createGoal(GhostFragmentEntity fragment, BooleanSupplier enabled) {
        return new Goal() {
            private final Map<UUID, Long> exposed = new HashMap<>();

            @Override
            public boolean canStart() {
                return enabled.getAsBoolean();
            }

            @Override
            public void stop() {
                exposed.clear();
            }

            @Override
            public void tick() {
                var world = fragment.getWorld();
                long now = world.getTime();
                if (now % 10 >= 2) return;
                exposed.entrySet().removeIf(entry -> world.getPlayerByUuid(entry.getKey()) == null);
                for (PlayerEntity player : world.getPlayers()) {
                    if (!player.isAlive() || !fragment.canTarget(player) || fragment.squaredDistanceTo(player) > 24 * 24) {
                        exposed.remove(player.getUuid());
                        continue;
                    }
                    player.addStatusEffect(new StatusEffectInstance(ModEffects.CYAN_GHOST_DOMAIN_TARGET, 25, 0, false, false), fragment);
                    Vec3d offset = player.getPos().subtract(fragment.getPos());
                    Vec3d lateral = new Vec3d(-offset.z, 0, offset.x).normalize();
                    double strength = fragment.percent() / 100.0;
                    player.addVelocity(lateral.x * strength * 0.23, offset.y < 6 ? strength * 0.09 : 0, lateral.z * strength * 0.23);
                    player.velocityModified = true;
                    long hitAt = exposed.computeIfAbsent(player.getUuid(), id -> now + 60);
                    if (now < hitAt) continue;
                    fragment.playSound(ModSounds.GHOST_WIND_SOUND, 0.5F, 1.0F);
                    FragmentRuleModules.strike(fragment, player, fragment.getSpiritualDamage());
                    exposed.put(player.getUuid(), now + 60);
                }
            }
        };
    }
}
