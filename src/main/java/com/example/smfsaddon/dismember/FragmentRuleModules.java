package com.example.smfsaddon.dismember;

import com.example.smfsaddon.SmfsAddon;
import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.example.smfsaddon.ghost.module.GhostRuleTuning;
import com.example.smfsaddon.pijiagu.UnionRules;
import com.xie.smfs.common.events.PlayerEvents;
import com.xie.smfs.damage.ModDamageSources;
import com.xie.smfs.effect.GhostPressureEffect;
import com.xie.smfs.entity.GhostEntity;
import com.xie.smfs.registry.ModEffects;
import com.xie.smfs.registry.ModEntities;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public final class FragmentRuleModules {
    private static final Map<String, List<Definition>> SOURCES = new HashMap<>();

    static {
        register("smfs:qiaomen_ghost", "fragment_knock", "敲门袭击", () -> new DoorRule(true));
        register("smfs:door_ghost", "fragment_door", "开门袭击", () -> new DoorRule(false));
        register("smfs:crying_ghost", "fragment_crying", "哭坟", () -> new PerformanceRule(FragmentPerformanceGoal.Kind.CRYING));
        register("smfs:gong_ghost", "fragment_gong", "敲锣", () -> new PerformanceRule(FragmentPerformanceGoal.Kind.GONG));
        register("smfs:suona_ghost", "fragment_suona", "吹唢呐", () -> new PerformanceRule(FragmentPerformanceGoal.Kind.SUONA));
        register("smfs:ganshi_bride_ghost", "fragment_beckon", "招手", () -> new PerformanceRule(FragmentPerformanceGoal.Kind.BECKON));
        register("smfs:ghost_pressure", "fragment_pressure", "近身压制", PressureRule::new);
        register("smfs:ghost_officer", "fragment_officer", "名额压制", true, OfficerRule::new);
        register("smfs:giant_male_corpse_ghost", "fragment_footprint", "脚印袭击", FragmentFootprintRule::new);
        register("smfs:ghost_wind", "fragment_wind", "鬼风侵袭", FragmentWindRule::new);
        register("smfs:luo_qian_ghost", "fragment_grave", "坟土冲击", GraveRule::new);
        register("smfs:untouchable_ghost", "fragment_touch", "受击反噬", TouchRule::new);
        register("smfs:death_sight_ghost", "fragment_death_sight", "直视袭击", () -> new NativeStrikeRule(NativeStrikeKind.SIGHT));
        register("smfs:burn_ghost", "fragment_burn", "燃烧袭击", () -> new NativeStrikeRule(NativeStrikeKind.BURN));
        register("smfs:water_ghost", "fragment_water", "水中袭击", () -> new NativeStrikeRule(NativeStrikeKind.WATER));
        register("smfs:lost_ghost", "fragment_lost", "遗忘袭击", () -> new NativeStrikeRule(NativeStrikeKind.FORGET));
        register("smfsaddon:pijiagu_skin", "fragment_skin", "触碰剥骨", SkinRule::new);
        register("smfsaddon:pijiagu_union", "fragment_wedding", "婚礼禁忌", WeddingRule::new);
    }

    private FragmentRuleModules() {
    }

    public static void register(String source, String id, String name, Supplier<FragmentRuleModule> factory) {
        register(source, id, name, false, factory);
    }

    public static void register(String source, String id, String name, boolean replacesNativePredicate, Supplier<FragmentRuleModule> factory) {
        Definition definition = new Definition(new Identifier("smfsaddon", id), name, replacesNativePredicate, factory);
        SOURCES.compute(source, (key, current) -> {
            if (current == null) return List.of(definition);
            if (current.stream().anyMatch(rule -> rule.id().equals(definition.id()))) {
                throw new IllegalArgumentException("Duplicate fragment rule " + definition.id() + " for " + source);
            }
            var combined = new ArrayList<>(current);
            combined.add(definition);
            return List.copyOf(combined);
        });
    }

    public static List<Definition> forSource(String source) {
        return SOURCES.getOrDefault(source, List.of());
    }

    public static void strike(GhostFragmentEntity fragment, PlayerEntity player, float damage) {
        if (damage <= 0 || !player.isAlive() || !fragment.canTarget(player)) return;
        var source = fragment.getDamageSources().create(ModDamageSources.GHOST, fragment);
        PlayerEvents.handleSpiritDamage(player, damage, damage, source);
    }

    public record Definition(Identifier id, String name, boolean replacesNativePredicate, Supplier<FragmentRuleModule> factory) {
        public boolean enabled() {
            return GhostRuleTuning.isEnabled(id);
        }
    }

    private record DoorRule(boolean knocking) implements FragmentRuleModule {
        @Override
        public Goal createGoal(GhostFragmentEntity fragment, BooleanSupplier enabled) {
            return new FragmentDoorGoal(fragment, enabled, knocking);
        }
    }

    private record PerformanceRule(FragmentPerformanceGoal.Kind kind) implements FragmentRuleModule {
        @Override
        public Goal createGoal(GhostFragmentEntity fragment, BooleanSupplier enabled) {
            return new FragmentPerformanceGoal(fragment, enabled, kind);
        }
    }

    private static final class PressureRule implements FragmentRuleModule {
        @Override
        public boolean matches(GhostFragmentEntity fragment, PlayerEntity player) {
            return fragment.squaredDistanceTo(player) <= 32 * 32 && fragment.getVisibilityCache().canSee(player);
        }

        @Override
        public boolean strikePlayer(GhostFragmentEntity fragment, PlayerEntity player) {
            if (player.hasStatusEffect(ModEffects.GHOST_PRESSURE)) return false;
            int duration = fragment.percent();
            return duration > 0 && player.addStatusEffect(GhostPressureEffect.createEffect(fragment, duration, 1), fragment);
        }
    }

    private static final class OfficerRule implements FragmentRuleModule {
        private boolean isAvailableGhost(GhostFragmentEntity fragment, GhostEntity ghost) {
            return ghost.isAlive() && !ghost.isDeadlocked() && !ghost.isSuppressed() && fragment.canTarget(ghost)
                    && ghost.getType() != ModEntities.GIANT_MALE_CORPSE_GHOST && ghost.getType() != ModEntities.LUO_QIAN_GHOST;
        }

        @Override
        public boolean matchesLiving(GhostFragmentEntity fragment, LivingEntity target) {
            return fragment.isInheritedRuleReady() && target instanceof GhostEntity ghost && isAvailableGhost(fragment, ghost);
        }

        @Override
        public boolean matches(GhostFragmentEntity fragment, PlayerEntity player) {
            int originalQuota = Math.max(1, fragment.originalSnapshot().getInt("SuppressionQuota"));
            int quota = Math.max(1, Math.round(originalQuota * fragment.percent() / 100.0F));
            double range = Math.min(64 + (originalQuota - 1) * 20, 160);
            if (!fragment.isInheritedRuleReady() || fragment.squaredDistanceTo(player) > range * range) return false;
            if (!fragment.getWorld().getEntitiesByClass(GhostEntity.class, fragment.getBoundingBox().expand(range),
                    ghost -> isAvailableGhost(fragment, ghost)).isEmpty()) return false;
            int combined = 0;
            for (PlayerEntity nearby : fragment.getWorld().getPlayers()) {
                if (nearby.isAlive() && nearby.squaredDistanceTo(player) <= 9.0) combined += PlayerEvents.countOccupiedGhostSlots(nearby);
            }
            return combined <= quota;
        }

        @Override
        public boolean strikePlayer(GhostFragmentEntity fragment, PlayerEntity player) {
            player.addStatusEffect(new StatusEffectInstance(ModEffects.SILENCE, Math.max(1, 60 * fragment.percent() / 100)), fragment);
            return false;
        }
    }

    private enum NativeStrikeKind {
        SIGHT, BURN, WATER, FORGET
    }

    private static final class NativeStrikeRule implements FragmentRuleModule {
        private final NativeStrikeKind kind;
        private long readyAt;

        private NativeStrikeRule(NativeStrikeKind kind) {
            this.kind = kind;
        }

        @Override
        public boolean strikeOnNativeMatch(GhostFragmentEntity fragment, PlayerEntity player) {
            long now = fragment.getWorld().getTime();
            if (now < readyAt || !fragment.isInheritedRuleReady()) return true;
            int ratio = fragment.percent();
            switch (kind) {
                case SIGHT -> player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 60 * ratio / 100), fragment);
                case BURN -> {
                    player.setFireTicks(Math.max(0, player.getFireTicks()) + ratio);
                    player.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 60 * ratio / 100, 1), fragment);
                }
                case WATER -> {
                    player.addStatusEffect(new StatusEffectInstance(StatusEffects.WATER_BREATHING, 80 * ratio / 100), fragment);
                    player.setAir(Math.max(-20, player.getAir() - (player.getMaxAir() + 20) * ratio / 100));
                }
                case FORGET -> {
                    var effect = switch (fragment.getRandom().nextInt(3)) {
                        case 0 -> StatusEffects.SLOWNESS;
                        case 1 -> StatusEffects.BLINDNESS;
                        default -> StatusEffects.WEAKNESS;
                    };
                    player.addStatusEffect(new StatusEffectInstance(effect, 200 * ratio / 100, 1), fragment);
                }
            }
            FragmentRuleModules.strike(fragment, player, fragment.getSpiritualDamage());
            readyAt = now + switch (kind) {
                case WATER -> 30;
                case FORGET -> 800;
                default -> 20;
            };
            return true;
        }
    }

    private static final class SkinRule implements FragmentRuleModule {
        private long readyAt;

        @Override
        public boolean matches(GhostFragmentEntity fragment, PlayerEntity player) {
            return fragment.getWorld().getTime() >= readyAt && fragment.squaredDistanceTo(player) <= 24 * 24;
        }

        @Override
        public boolean strikePlayer(GhostFragmentEntity fragment, PlayerEntity player) {
            readyAt = fragment.getWorld().getTime() + 160;
            player.addStatusEffect(new StatusEffectInstance(SmfsAddon.SKIN_SHED, 2 * fragment.percent(), 0, false, true), fragment);
            fragment.playSound(SoundEvents.ENTITY_ELDER_GUARDIAN_CURSE, 1.0F, 1.4F);
            return true;
        }
    }

    private static final class GraveRule implements FragmentRuleModule {
        @Override
        public Goal createGoal(GhostFragmentEntity fragment, BooleanSupplier enabled) {
            return new Goal() {
                private PlayerEntity target;
                private long readyAt;

                @Override
                public boolean canStart() {
                    if (!enabled.getAsBoolean() || fragment.getWorld().getTime() < readyAt) return false;
                    readyAt = fragment.getWorld().getTime() + 20;
                    for (PlayerEntity player : fragment.getWorld().getPlayers()) {
                        if (player.isAlive() && fragment.canTarget(player)
                                && fragment.getBoundingBox().expand(25, 10, 25).intersects(player.getBoundingBox())) {
                            target = player;
                            return true;
                        }
                    }
                    return false;
                }

                @Override
                public void start() {
                    var world = fragment.getWorld();
                    var dirt = ModEntities.FLOATING_DIRT.create(world);
                    if (dirt == null) return;
                    dirt.init(fragment.getX(), fragment.getY(), fragment.getZ(), fragment.getX(), fragment.getZ());
                    dirt.setPosition(fragment.getX(), fragment.getY() + 1.5, fragment.getZ());
                    dirt.setExplosionDamage(fragment.getSpiritualDamage() * 0.8F);
                    dirt.setTrackingTarget(target.getX(), target.getY(), target.getZ());
                    world.spawnEntity(dirt);
                    readyAt = world.getTime() + 300;
                }

                @Override
                public boolean shouldContinue() {
                    return false;
                }
            };
        }
    }

    private static final class TouchRule implements FragmentRuleModule {
        @Override
        public boolean attackedBy(GhostFragmentEntity fragment, PlayerEntity player) {
            if (fragment.percent() > 0) {
                player.addStatusEffect(new StatusEffectInstance(ModEffects.SPIRIT_EROSION, 24 * fragment.percent(), 19), fragment);
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 2 * fragment.percent(), 254), fragment);
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 3 * fragment.percent(), 254), fragment);
            }
            return false;
        }
    }

    private static final class WeddingRule implements FragmentRuleModule {
        private final Map<UUID, Integer> backTurns = new HashMap<>();

        @Override
        public void beforeScan(GhostFragmentEntity fragment, ServerWorld world) {
            backTurns.keySet().removeIf(id -> !(world.getEntity(id) instanceof PlayerEntity player)
                    || !fragment.canTarget(player) || fragment.squaredDistanceTo(player) > UnionRules.RANGE * UnionRules.RANGE);
        }

        @Override
        public boolean matches(GhostFragmentEntity fragment, PlayerEntity player) {
            return fragment.age % 10 == 0 && fragment.squaredDistanceTo(player) <= UnionRules.RANGE * UnionRules.RANGE
                    && (UnionRules.turnedAway(fragment, player, backTurns) || UnionRules.emptyHanded(player, fragment.getWorld().getTime())
                    || UnionRules.beyondAltar(fragment, player));
        }

        @Override
        public boolean attackedBy(GhostFragmentEntity fragment, PlayerEntity player) {
            return true;
        }

        @Override
        public void reset() {
            backTurns.clear();
        }
    }
}
