package com.example.smfsaddon.dismember;

import com.example.smfsaddon.SmfsAddon;
import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.example.smfsaddon.ghost.module.GhostModuleDispatcher;
import com.example.smfsaddon.ghost.module.LingyiHost;
import com.xie.smfs.entity.GhostEntity;
import com.xie.smfs.entity.other.PlayerGhostEntity;
import com.xie.smfs.item.RedGhostCandleItem;
import com.xie.smfs.manager.CoffinEffectManager;
import com.xie.smfs.manager.GoldBlockProtectionManager;
import com.xie.smfs.network.packets.common.c2s.SpectateModePacket;
import com.xie.smfs.registry.ModEffects;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.goal.GoalSelector;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

public final class GhostFragmentRules {
    private static final ClassValue<Boolean> NATIVE_PREDICATE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("shouldAttackPlayer", PlayerEntity.class).getDeclaringClass() != GhostEntity.class;
            } catch (NoSuchMethodException exception) {
                return false;
            }
        }
    };
    private NbtCompound state = new NbtCompound();
    private GhostEntity shadow;
    private boolean resolved;
    private boolean failed;
    private String boundSource;
    private boolean replacesNativePredicate;
    private final List<Goal> goals = new ArrayList<>();
    private List<BoundRule> boundRules = List.of();

    public void bind(GhostFragmentEntity fragment, GoalSelector selector) {
        String sourceType = fragment.appearance().getString("Type");
        if (sourceType.equals(boundSource)) return;
        boundSource = sourceType;
        goals.forEach(selector::remove);
        goals.clear();
        boundRules = FragmentRuleModules.forSource(sourceType).stream()
                .map(definition -> new BoundRule(definition, definition.factory().get())).toList();
        replacesNativePredicate = boundRules.stream().anyMatch(rule -> rule.definition.replacesNativePredicate());
        for (BoundRule rule : boundRules) {
            Goal goal = rule.module.createGoal(fragment, () -> rule.definition.enabled() && fragment.canUseInheritedRules());
            if (goal == null) continue;
            selector.add(3, goal);
            goals.add(goal);
        }
    }

    public void beforeScan(GhostFragmentEntity fragment, ServerWorld world) {
        for (BoundRule rule : boundRules) {
            if (rule.definition.enabled()) rule.module.beforeScan(fragment, world);
        }
    }

    public boolean matchesLiving(GhostFragmentEntity fragment, LivingEntity target) {
        for (BoundRule rule : boundRules) {
            if (rule.definition.enabled() && rule.module.matchesLiving(fragment, target)) return true;
        }
        return false;
    }

    public boolean attackedBy(GhostFragmentEntity fragment, PlayerEntity player) {
        boolean pursue = false;
        for (BoundRule rule : boundRules) {
            if (rule.definition.enabled()) pursue |= rule.module.attackedBy(fragment, player);
        }
        return pursue;
    }

    public boolean strikePlayer(GhostFragmentEntity fragment, PlayerEntity player) {
        for (BoundRule rule : boundRules) {
            if (rule.definition.enabled() && rule.module.strikePlayer(fragment, player)) return true;
        }
        return false;
    }

    public void resetModules() {
        for (BoundRule rule : boundRules) rule.module.reset();
    }

    public boolean isReady(long time) {
        return state.getLong("ReadyAt") <= time;
    }

    public void capture(GhostEntity source) {
        state.putBoolean("Enabled", source.isKillingRulesEnabled());
        state.putFloat("Range", source.getGhostDomainRadius());
        state.putInt("DomainLevel", source.getGhostDomainLevel());
        if (source.attackCooldown > 0) {
            state.putLong("ReadyAt", source.getWorld().getTime() + source.attackCooldown);
        }
        state.put("Modules", ((LingyiHost) source).modules().writeNbt());
        if (source instanceof PlayerGhostEntity) {
            NbtCompound sourceNbt = new NbtCompound();
            source.writeCustomDataToNbt(sourceNbt);
            state.put("PlayerGhosts", sourceNbt.getCompound("PlayerGhosts"));
        }
    }

    public NbtCompound writeNbt() {
        NbtCompound nbt = state.copy();
        if (shadow != null) nbt.put("Modules", ((LingyiHost) shadow).modules().writeNbt());
        return nbt;
    }

    public void readNbt(NbtCompound nbt) {
        state = nbt.copy();
        shadow = null;
        resolved = false;
        failed = false;
        boundSource = null;
    }

    public boolean enabled() {
        return !state.contains("Enabled") || state.getBoolean("Enabled");
    }

    private void resolve(LivingEntity fragment, String sourceType) {
        if (!resolved) {
            resolved = true;
            Identifier id = Identifier.tryParse(sourceType);
            if (id != null) {
                try {
                    if (Registries.ENTITY_TYPE.get(id).create(fragment.getWorld()) instanceof GhostEntity ghost) {
                        if (ghost instanceof PlayerGhostEntity && state.contains("PlayerGhosts")) {
                            NbtCompound playerState = new NbtCompound();
                            playerState.put("PlayerGhosts", state.getCompound("PlayerGhosts"));
                            ghost.readCustomDataFromNbt(playerState);
                        }
                        if (state.contains("Range")) ghost.setGhostDomainRadius(state.getFloat("Range"));
                        if (state.contains("DomainLevel")) ghost.setGhostDomainLevel(state.getInt("DomainLevel"));
                        ghost.setKillingRulesEnabled(enabled());
                        ((LingyiHost) ghost).modules().readNbt(state.getCompound("Modules"));
                        shadow = ghost;
                    }
                } catch (RuntimeException exception) {
                    SmfsAddon.LOGGER.warn("Cannot create fragment rule source {}", id, exception);
                }
            }
        }
    }

    public boolean hasNativePredicate(LivingEntity fragment, String sourceType) {
        resolve(fragment, sourceType);
        return shadow != null && NATIVE_PREDICATE.get(shadow.getClass());
    }

    public double prepare(LivingEntity fragment, String sourceType) {
        resolve(fragment, sourceType);
        if (shadow == null) return 0;
        shadow.refreshPositionAndAngles(fragment.getX(), fragment.getY(), fragment.getZ(), fragment.getYaw(), fragment.getPitch());
        shadow.bodyYaw = fragment.bodyYaw;
        shadow.setHeadYaw(fragment.getHeadYaw());
        shadow.age = fragment.age;
        shadow.attackCooldown = (int) Math.max(0, Math.min(state.getLong("ReadyAt") - fragment.getWorld().getTime(), Integer.MAX_VALUE));
        float range = state.contains("Range") ? state.getFloat("Range") : shadow.getGhostDomainRadius();
        return range > 0 ? range : 48;
    }

    private record BoundRule(FragmentRuleModules.Definition definition, FragmentRuleModule module) {
    }

    public Attack match(GhostFragmentEntity fragment, PlayerEntity player, boolean inNativeRange) {
        if (inNativeRange && shadow != null && !failed) {
            try {
                switch (GhostModuleDispatcher.attackVerdict((LingyiHost) shadow, player)) {
                    case ALLOW -> { return Attack.PURSUE; }
                    case DENY -> { return Attack.NONE; }
                    case ABSTAIN -> { }
                }
                if (!replacesNativePredicate && shadow.shouldAttackPlayer(player)) {
                    for (BoundRule rule : boundRules) {
                        if (rule.definition.enabled() && rule.module.strikeOnNativeMatch(fragment, player)) return Attack.HIT;
                    }
                    return Attack.PURSUE;
                }
            } catch (RuntimeException exception) {
                failed = true;
                SmfsAddon.LOGGER.warn("Cannot evaluate fragment rule for {}", shadow.getType(), exception);
            }
        }
        for (BoundRule rule : boundRules) {
            if (rule.definition.enabled() && rule.module.matches(fragment, player)) return Attack.PURSUE;
        }
        return Attack.NONE;
    }

    public enum Attack {
        NONE, PURSUE, HIT
    }

    public static boolean isProtected(PlayerEntity player) {
        return player.isCreative() || player.isSpectator()
                || RedGhostCandleItem.isHoldingCandle(player)
                || CoffinEffectManager.isPlayerInGoldCoffin(player)
                || GoldBlockProtectionManager.isPlayerInGoldBlockShelter(player)
                || SpectateModePacket.isInSpectatorMode(player.getUuid())
                || player.hasStatusEffect(ModEffects.SPIRIT_IMMUNITY);
    }
}
