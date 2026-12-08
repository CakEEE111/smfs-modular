package com.example.smfsaddon.dismember;

import com.example.smfsaddon.SmfsAddon;
import com.example.smfsaddon.crossing.GhostRuleCrossing;
import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.example.smfsaddon.ghost.module.AttackVerdict;
import com.example.smfsaddon.ghost.module.GhostModuleDispatcher;
import com.example.smfsaddon.ghost.module.GhostModules;
import com.example.smfsaddon.ghost.module.LingyiHost;
import com.example.smfsaddon.ghost.module.impl.CrossingModule;
import com.example.smfsaddon.mixin.GhostAttackInvoker;
import com.example.smfsaddon.mixin.GhostMasterFragmentAccessor;
import com.xie.smfs.common.events.PlayerEvents;
import com.xie.smfs.entity.GhostEntity;
import com.xie.smfs.entity.GhostMasterEntity;
import com.xie.smfs.entity.other.PlayerGhostEntity;
import com.xie.smfs.item.RedGhostCandleItem;
import com.xie.smfs.item.SpiritWeapon;
import com.xie.smfs.manager.CoffinEffectManager;
import com.xie.smfs.manager.GoldBlockProtectionManager;
import com.xie.smfs.network.packets.common.c2s.SpectateModePacket;
import com.xie.smfs.registry.ModEffects;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.goal.GoalSelector;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GhostFragmentRules {
    private static final List<EntityAttribute> INHERITED_ATTRIBUTES = List.of(EntityAttributes.GENERIC_MAX_HEALTH,
            EntityAttributes.GENERIC_ATTACK_DAMAGE, EntityAttributes.GENERIC_MOVEMENT_SPEED, EntityAttributes.GENERIC_ARMOR,
            EntityAttributes.GENERIC_ARMOR_TOUGHNESS, EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, EntityAttributes.GENERIC_FOLLOW_RANGE);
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
    private boolean hostileMaster;
    private boolean resolved;
    private boolean failed;
    private String boundSource;
    private List<Identifier> boundCrossings = List.of();
    private LingyiHost moduleHost;
    private boolean replacesNativePredicate;
    private final List<Goal> goals = new ArrayList<>();
    private List<BoundRule> boundRules = List.of();
    private List<BoundRule> allBindings = List.of();
    private final Map<Identifier, List<BoundRule>> crossedRules = new LinkedHashMap<>();

    public void bind(GhostFragmentEntity fragment, GoalSelector selector) {
        if (moduleHost == null) {
            moduleHost = GhostModules.of(fragment);
        }
        String sourceType = fragment.appearance().getString("Type");
        var crossings = CrossingModule.types(moduleHost.modules().get(CrossingModule.ID));
        if (sourceType.equals(boundSource) && crossings.equals(boundCrossings)) return;
        boundSource = sourceType;
        boundCrossings = List.copyOf(crossings);
        goals.forEach(selector::remove);
        goals.clear();
        boundRules = bindRules(fragment, selector, sourceRules(sourceType), false);
        replacesNativePredicate = boundRules.stream().anyMatch(rule -> rule.definition.replacesNativePredicate());
        crossedRules.clear();
        for (Identifier type : boundCrossings) {
            if (ownsSourceRule() && type.toString().equals(sourceType)) continue;
            crossedRules.computeIfAbsent(type, id -> bindRules(fragment, selector, FragmentRuleModules.forSource(id.toString()), true));
        }
        List<BoundRule> active = new ArrayList<>(boundRules);
        crossedRules.values().forEach(active::addAll);
        allBindings = List.copyOf(active);
    }

    private List<BoundRule> bindRules(GhostFragmentEntity fragment, GoalSelector selector,
                                     List<FragmentRuleModules.Definition> definitions, boolean crossed) {
        List<BoundRule> rules = definitions.stream().map(definition -> new BoundRule(definition, definition.factory().get())).toList();
        for (BoundRule rule : rules) {
            Goal goal = rule.module.createGoal(fragment,
                    () -> rule.definition.enabled() && fragment.canUseInheritedRules() && (!crossed || CrossingModule.isStrikeEnabled()));
            if (goal == null) continue;
            selector.add(3, goal);
            goals.add(goal);
        }
        return rules;
    }

    public void beforeScan(GhostFragmentEntity fragment, ServerWorld world) {
        for (BoundRule rule : activeBindings()) {
            if (rule.definition.enabled()) rule.module.beforeScan(fragment, world);
        }
    }

    public boolean matchesLiving(GhostFragmentEntity fragment, LivingEntity target) {
        for (BoundRule rule : activeBindings()) {
            if (rule.definition.enabled() && rule.module.matchesLiving(fragment, target)) return true;
        }
        return false;
    }

    private List<BoundRule> activeBindings() {
        return CrossingModule.isStrikeEnabled() ? allBindings : boundRules;
    }

    public Attack attackedBy(GhostFragmentEntity fragment, PlayerEntity player) {
        Attack attack = reactsToDamage(boundRules, fragment, player) ? Attack.PURSUE : Attack.NONE;
        if (CrossingModule.isStrikeEnabled()) {
            for (var entry : crossedRules.entrySet()) {
                if (reactsToDamage(entry.getValue(), fragment, player) && attack == Attack.NONE) {
                    attack = Attack.crossedPursuit(entry.getKey());
                }
            }
        }
        return attack;
    }

    private boolean reactsToDamage(List<BoundRule> rules, GhostFragmentEntity fragment, PlayerEntity player) {
        boolean pursue = false;
        for (BoundRule rule : rules) {
            if (rule.definition.enabled()) pursue |= rule.module.attackedBy(fragment, player);
        }
        return pursue;
    }

    public boolean canContinueCrossedPursuit(Identifier type) {
        if (type == null) return true;
        var rules = crossedRules.get(type);
        return CrossingModule.isStrikeEnabled() && rules != null
                && (rules.isEmpty() || rules.stream().anyMatch(rule -> rule.definition.enabled()));
    }

    public boolean strikePlayer(GhostFragmentEntity fragment, PlayerEntity player, Identifier crossedType) {
        var rules = crossedType == null ? boundRules : crossedRules.getOrDefault(crossedType, List.of());
        for (BoundRule rule : rules) {
            if (rule.definition.enabled() && rule.module.strikePlayer(fragment, player)) return true;
        }
        return false;
    }

    public void resetModules() {
        for (BoundRule rule : boundRules) rule.module.reset();
        for (var rules : crossedRules.values()) for (BoundRule rule : rules) rule.module.reset();
    }

    public boolean isReady(long time) {
        return state.getLong("ReadyAt") <= time;
    }

    public void capture(GhostFragmentEntity fragment, GhostEntity source) {
        state.putBoolean("Enabled", source.isKillingRulesEnabled());
        state.putFloat("Range", source.getGhostDomainRadius());
        state.putInt("DomainLevel", source.getGhostDomainLevel());
        state.putBoolean("ChaseAfterRule", source.isEnableChaseAfterRule());
        if (source.attackCooldown > 0) {
            state.putLong("ReadyAt", source.getWorld().getTime() + source.attackCooldown);
        }
        moduleHost = GhostModules.of(fragment);
        moduleHost.modules().readNbt(GhostModules.of(source).modules().writeNbt());
        if (source instanceof PlayerGhostEntity) {
            NbtCompound sourceNbt = new NbtCompound();
            source.writeCustomDataToNbt(sourceNbt);
            state.put("PlayerGhosts", sourceNbt.getCompound("PlayerGhosts"));
        }
    }

    public NbtCompound writeNbt() {
        NbtCompound nbt = state.copy();
        if (moduleHost != null) nbt.put("Modules", moduleHost.modules().writeNbt());
        return nbt;
    }

    public void readNbt(GhostFragmentEntity fragment, NbtCompound nbt) {
        state = nbt.copy();
        moduleHost = GhostModules.of(fragment);
        moduleHost.modules().readNbt(state.getCompound("Modules"));
        state.remove("Modules");
        shadow = null;
        hostileMaster = false;
        resolved = false;
        failed = false;
        boundSource = null;
    }

    public boolean enabled() {
        return !state.contains("Enabled") || state.getBoolean("Enabled");
    }

    public boolean hasAssignedRules() {
        return !state.contains("HasAssignedRules") || state.getBoolean("HasAssignedRules");
    }

    private boolean ownsSourceRule() {
        return !state.contains("SourceRule") || state.getBoolean("SourceRule");
    }

    public List<FragmentRuleModules.Definition> sourceRules(String sourceType) {
        return ownsSourceRule() ? FragmentRuleModules.forSource(sourceType) : List.of();
    }

    static boolean hasSourceRule(LivingEntity source, String sourceType) {
        return !FragmentRuleModules.forSource(sourceType).isEmpty() || sourceHasNativePredicate(source, sourceType);
    }

    private static boolean sourceHasNativePredicate(LivingEntity source, String sourceType) {
        if (source instanceof GhostMasterEntity master) {
            return ((GhostMasterFragmentAccessor) master).smfsaddon$attacksPlayers();
        }
        return source instanceof GhostEntity && !"smfs:ghost_merchant".equals(sourceType)
                && !"smfsaddon:pijiagu_hall".equals(sourceType) && NATIVE_PREDICATE.get(source.getClass());
    }

    private void resolve(LivingEntity fragment, String sourceType) {
        if (!resolved) {
            resolved = true;
            Identifier id = Identifier.tryParse(sourceType);
            if (id != null) {
                try {
                    var source = Registries.ENTITY_TYPE.get(id).create(fragment.getWorld());
                    if (source instanceof GhostEntity ghost) {
                        if (ghost instanceof PlayerGhostEntity && state.contains("PlayerGhosts")) {
                            NbtCompound playerState = new NbtCompound();
                            playerState.put("PlayerGhosts", state.getCompound("PlayerGhosts"));
                            ghost.readCustomDataFromNbt(playerState);
                        }
                        if (state.contains("Range")) ghost.setGhostDomainRadius(state.getFloat("Range"));
                        if (state.contains("DomainLevel")) ghost.setGhostDomainLevel(state.getInt("DomainLevel"));
                        if (state.contains("ChaseAfterRule")) ghost.setEnableChaseAfterRule(state.getBoolean("ChaseAfterRule"));
                        else if (fragment instanceof GhostFragmentEntity part
                                && part.originalSnapshot().contains("EnableChaseAfterRule")) {
                            ghost.setEnableChaseAfterRule(part.originalSnapshot().getBoolean("EnableChaseAfterRule"));
                        }
                        ghost.setKillingRulesEnabled(enabled());
                        shadow = ghost;
                    } else if (source instanceof GhostMasterEntity master) {
                        hostileMaster = ((GhostMasterFragmentAccessor) master).smfsaddon$attacksPlayers();
                    }
                } catch (RuntimeException exception) {
                    SmfsAddon.LOGGER.warn("Cannot create fragment rule source {}", id, exception);
                }
            }
        }
    }

    public boolean hasNativePredicate(LivingEntity fragment, String sourceType) {
        if (!ownsSourceRule()) return false;
        resolve(fragment, sourceType);
        return hostileMaster || sourceHasNativePredicate(shadow, sourceType);
    }

    public double prepare(LivingEntity fragment, String sourceType) {
        resolve(fragment, sourceType);
        if (shadow == null) return hostileMaster ? 10 : 48;
        syncSourcePosition(fragment);
        if (fragment instanceof GhostFragmentEntity part) syncSourceAttributes(part);
        long readyAt = Math.max(state.getLong("ReadyAt"), state.getLong("NextNativeStrike"));
        shadow.attackCooldown = (int) Math.max(0, Math.min(readyAt - fragment.getWorld().getTime(), Integer.MAX_VALUE));
        double range = state.contains("Range") ? state.getFloat("Range") : shadow.getGhostDomainRadius();
        if (range <= 0) range = 48;
        return range;
    }

    private void syncSourcePosition(LivingEntity fragment) {
        shadow.refreshPositionAndAngles(fragment.getX(), fragment.getY(), fragment.getZ(), fragment.getYaw(), fragment.getPitch());
        shadow.bodyYaw = fragment.bodyYaw;
        shadow.setHeadYaw(fragment.getHeadYaw());
        shadow.age = fragment.age;
    }

    private void syncSourceAttributes(GhostFragmentEntity fragment) {
        for (EntityAttribute attribute : INHERITED_ATTRIBUTES) {
            var sourceAttribute = shadow.getAttributeInstance(attribute);
            var fragmentAttribute = fragment.getAttributeInstance(attribute);
            if (sourceAttribute != null && fragmentAttribute != null) sourceAttribute.setBaseValue(fragmentAttribute.getValue());
        }
        shadow.setHealth(fragment.getHealth());
        shadow.setMaxSpiritualStrength(fragment.getMaxSpiritualStrength());
        shadow.setSpiritualStrength(fragment.getSpiritualStrength());
        shadow.setSpiritualDamage(fragment.getSpiritualDamage());
        shadow.setSpiritualResistance(fragment.getSpiritualResistance());
        shadow.setRecoveryFactor(fragment.getRecoveryFactor());
    }

    private boolean executeSourceAttack(GhostFragmentEntity fragment, PlayerEntity player, long now) {
        if (shadow.attackCooldown > 0 || fragment.getSpiritualDamage() <= 0) return false;
        ((GhostAttackInvoker) shadow).smfsaddon$executePlayerAttack(player);
        if (shadow.attackCooldown <= 0) return false;
        state.putLong("NextNativeStrike", now + Math.max(20, shadow.attackCooldown));
        return true;
    }

    private record BoundRule(FragmentRuleModules.Definition definition, FragmentRuleModule module) {
    }

    public boolean matchesCrossedRule(GhostFragmentEntity fragment, Identifier type, PlayerEntity player) {
        var rules = crossedRules.get(type);
        if (rules == null) return false;
        double range = 48;
        boolean replacesPredicate = false;
        for (BoundRule rule : rules) {
            replacesPredicate |= rule.definition.replacesNativePredicate();
            if (!rule.definition.enabled()) continue;
            if (rule.module.matches(fragment, player)) return true;
            range = rule.module.nativeRange(range);
        }
        return !replacesPredicate && fragment.squaredDistanceTo(player) <= range * range && GhostRuleCrossing.ask(type, fragment, player);
    }

    public Attack match(GhostFragmentEntity fragment, PlayerEntity player, boolean inNativeRange) {
        if (inNativeRange && ownsSourceRule() && hostileMaster && PlayerEvents.countOccupiedGhostSlots(player) < 2
                && (SpiritWeapon.isSpiritWeapon(player.getMainHandStack()) || SpiritWeapon.isSpiritWeapon(player.getOffHandStack()))) {
            return Attack.PURSUE;
        }
        var decision = GhostModuleDispatcher.evaluateAttack(moduleHost, player,
                module -> inNativeRange || CrossingModule.ID.equals(module));
        if (decision.verdict() == AttackVerdict.DENY) return Attack.NONE;
        boolean direct = usesDirectAttack();
        if (inNativeRange) {
            Attack nativeAttack = matchSourceAttack(fragment, player, direct);
            if (nativeAttack != Attack.NONE) return nativeAttack;
        }
        if (decision.verdict() == AttackVerdict.ALLOW) {
            Identifier crossedType = decision.crossedType();
            if (crossedType != null) {
                for (BoundRule rule : crossedRules.getOrDefault(crossedType, List.of())) {
                    if (!rule.definition.enabled()) continue;
                    if (rule.module.strikeOnNativeMatch(fragment, player)) return Attack.HIT;
                    direct |= rule.module.useDirectNativeAttack();
                }
            }
            if (!direct) return Attack.crossedPursuit(crossedType);
            FragmentRuleModules.strike(fragment, player, fragment.getSpiritualDamage());
            return Attack.HIT;
        }
        for (BoundRule rule : boundRules) {
            if (rule.definition.enabled() && rule.module.matches(fragment, player)) return Attack.PURSUE;
        }
        return Attack.NONE;
    }

    private boolean usesDirectAttack() {
        if (shadow != null) return !shadow.isEnableChaseAfterRule() || shadow.getGhostDomainLevel() >= 1;
        return state.getInt("DomainLevel") >= 1 || (state.contains("ChaseAfterRule") && !state.getBoolean("ChaseAfterRule"));
    }

    private Attack matchSourceAttack(GhostFragmentEntity fragment, PlayerEntity player, boolean direct) {
        if (shadow == null || failed || !ownsSourceRule() || replacesNativePredicate) return Attack.NONE;
        try {
            double range = state.contains("Range") ? state.getFloat("Range") : shadow.getGhostDomainRadius();
            if (range <= 0) range = 48;
            for (BoundRule rule : boundRules) {
                if (rule.definition.enabled()) range = rule.module.nativeRange(range);
            }
            if (fragment.squaredDistanceTo(player) > range * range || !shadow.shouldAttackPlayer(player)) return Attack.NONE;
            for (BoundRule rule : boundRules) {
                if (!rule.definition.enabled()) continue;
                if (rule.module.strikeOnNativeMatch(fragment, player)) return Attack.HIT;
                direct |= rule.module.useDirectNativeAttack();
            }
            if (!direct) return Attack.PURSUE;
            return executeSourceAttack(fragment, player, fragment.getWorld().getTime()) ? Attack.HIT : Attack.NONE;
        } catch (RuntimeException exception) {
            failed = true;
            SmfsAddon.LOGGER.warn("Cannot evaluate fragment rule for {}", shadow.getType(), exception);
            return Attack.NONE;
        }
    }

    public record Attack(boolean pursues, Identifier crossedType) {
        public static final Attack NONE = new Attack(false, null);
        public static final Attack HIT = new Attack(false, null);
        public static final Attack PURSUE = new Attack(true, null);

        private static Attack crossedPursuit(Identifier type) {
            return type == null ? PURSUE : new Attack(true, type);
        }
    }

    public static boolean isProtected(PlayerEntity player) {
        return protectionReason(player) != null;
    }

    public static String protectionReason(PlayerEntity player) {
        if (player.isCreative()) return "创造模式";
        if (player.isSpectator() || SpectateModePacket.isInSpectatorMode(player.getUuid())) return "旁观模式";
        if (RedGhostCandleItem.isHoldingCandle(player)) return "红鬼烛";
        if (CoffinEffectManager.isPlayerInGoldCoffin(player)) return "黄金棺";
        if (GoldBlockProtectionManager.isPlayerInGoldBlockShelter(player)) return "金块庇护";
        if (player.hasStatusEffect(ModEffects.SPIRIT_IMMUNITY)) return "灵异免疫";
        return null;
    }
}
