package com.example.smfsaddon.dismember;

import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.xie.smfs.entity.GhostEntity;
import com.xie.smfs.entity.ghost.GhostDreamEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.FuzzyTargeting;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.EnumSet;

public final class FragmentRejoinGoal extends Goal {
    private static final int RETRY_INTERVAL = 20;
    private final GhostFragmentEntity fragment;
    private GhostFragmentEntity partner;
    private long nextSearch;
    private long nextPath;

    public FragmentRejoinGoal(GhostFragmentEntity fragment) {
        this.fragment = fragment;
        setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        if (!(fragment.getWorld() instanceof ServerWorld world) || world.getTime() < nextSearch) return false;
        nextSearch = world.getTime() + RETRY_INTERVAL;
        if (!fragment.isReadyToRejoin(world)) return false;
        partner = fragment.findPartner(world);
        return shouldContinue();
    }

    @Override
    public boolean shouldContinue() {
        return fragment.getWorld() instanceof ServerWorld world && partner != null && partner.isAlive()
                && partner.isReadyToRejoin(world) && fragment.isReadyToRejoin(world);
    }

    @Override
    public void start() {
        nextPath = 0;
        fragment.getNavigation().stop();
    }

    @Override
    public void stop() {
        partner = null;
        fragment.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (!(fragment.getWorld() instanceof ServerWorld world) || !shouldContinue()) return;
        fragment.getLookControl().lookAt(partner, 30, 30);
        if (world.getTime() < nextPath) return;
        nextPath = world.getTime() + RETRY_INTERVAL;
        if (tryRejoin(world, fragment, partner)) return;
        var navigation = fragment.getNavigation();
        if (!navigation.startMovingTo(partner, 1.15)) {
            Vec3d step = FuzzyTargeting.findTo(fragment, 12, 5, partner.getPos());
            if (step != null) navigation.startMovingTo(step.x, step.y, step.z, 1.15);
        }
    }

    private static boolean tryRejoin(ServerWorld world, GhostFragmentEntity first, GhostFragmentEntity second) {
        Vec3d midpoint = first.getPos().lerp(second.getPos(), 0.5);
        NbtCompound original = first.rejoinData(second);
        if (original.containsUuid("UUID") && world.getEntity(original.getUuid("UUID")) != null) return false;
        boolean hasSnapshot = !first.originalSnapshot().isEmpty() || !second.originalSnapshot().isEmpty();
        if (hasSnapshot) original.putBoolean("SmfsAddonRestoredFromFragments", true);
        if (!(EntityType.getEntityFromNbt(original, world).orElse(null) instanceof LivingEntity restored)) return false;
        if (restored instanceof GhostDreamEntity dream && first.fragmentOwnerId() != null) {
            var owner = world.getPlayerByUuid(first.fragmentOwnerId());
            if (owner == null) return false;
            dream.setOwner(owner);
            dream.setTamed(true);
        }
        if (!hasSnapshot) {
            for (EntityAttribute attribute : new EntityAttribute[] {EntityAttributes.GENERIC_MAX_HEALTH,
                    EntityAttributes.GENERIC_MOVEMENT_SPEED, EntityAttributes.GENERIC_ATTACK_DAMAGE, EntityAttributes.GENERIC_ARMOR,
                    EntityAttributes.GENERIC_ARMOR_TOUGHNESS, EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE}) {
                var value = restored.getAttributeInstance(attribute);
                if (value != null) value.setBaseValue(first.getAttributeValue(attribute) + second.getAttributeValue(attribute));
            }
        }
        restored.setHealth(Math.min(restored.getMaxHealth(), first.getHealth() + second.getHealth()));
        if (restored instanceof GhostEntity ghost) {
            int spirit = first.getSpiritualStrength() + second.getSpiritualStrength();
            ghost.setSpiritualStrength(Math.min(spirit, ghost.getMaxSpiritualStrength()));
            if (ghost.getMaxSpiritualStrength() > 0) ghost.setDeadlocked(spirit <= 0);
            if (original.contains(GhostDismemberment.ORIGINAL_RULES_ENABLED)) {
                ghost.setKillingRulesEnabled(original.getBoolean(GhostDismemberment.ORIGINAL_RULES_ENABLED));
            } else {
                NbtCompound rules = first.ruleSnapshot();
                if (rules.contains("Enabled")) ghost.setKillingRulesEnabled(rules.getBoolean("Enabled"));
            }
        }
        Vec3d[] positions = {midpoint, first.getPos(), second.getPos()};
        for (Vec3d position : positions) {
            restored.refreshPositionAndAngles(position.x, position.y, position.z, first.getYaw(), 0);
            restored.setVelocity(Vec3d.ZERO);
            var feet = restored.getBlockPos();
            if (!world.isInBuildLimit(feet) || !world.getChunkManager().isChunkLoaded(feet.getX() >> 4, feet.getZ() >> 4)
                    || !world.getWorldBorder().contains(feet)
                    || world.getBlockCollisions(restored, restored.getBoundingBox()).iterator().hasNext()) continue;
            if (!world.spawnEntity(restored)) return false;
            first.discard();
            second.discard();
            return true;
        }
        return false;
    }
}
