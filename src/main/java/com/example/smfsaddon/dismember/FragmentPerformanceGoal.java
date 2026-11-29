package com.example.smfsaddon.dismember;

import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.xie.smfs.common.events.PlayerEvents;
import com.xie.smfs.damage.ModDamageSources;
import com.xie.smfs.manager.AdvancementManager;
import com.xie.smfs.manager.GhostDomainManager;
import com.xie.smfs.registry.ModEffects;
import com.xie.smfs.registry.ModSounds;
import com.xie.smfs.util.GhostUtils;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.function.BooleanSupplier;

final class FragmentPerformanceGoal extends Goal {
    enum Kind {
        CRYING, GONG, SUONA, BECKON
    }

    private static final int DURATION = 200;
    private static final int COOLDOWN = 1200;
    private final GhostFragmentEntity fragment;
    private final BooleanSupplier enabled;
    private final Kind kind;
    private PlayerEntity target;
    private long nextSearch;
    private long started;
    private int pulse;

    FragmentPerformanceGoal(GhostFragmentEntity fragment, BooleanSupplier enabled, Kind kind) {
        this.fragment = fragment;
        this.enabled = enabled;
        this.kind = kind;
        setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        if (!enabled.getAsBoolean() || fragment.getTarget() != null || fragment.getWorld().getTime() < nextSearch
                || !fragment.isInheritedRuleReady()) return false;
        nextSearch = fragment.getWorld().getTime() + 20;
        target = fragment.getWorld().getPlayers().stream().filter(this::affected)
                .min(Comparator.comparingDouble(fragment::squaredDistanceTo)).orElse(null);
        return target != null;
    }

    @Override
    public boolean shouldContinue() {
        return enabled.getAsBoolean() && target != null && (kind == Kind.CRYING || affected(target));
    }

    @Override
    public void start() {
        started = fragment.getWorld().getTime();
        pulse = 0;
        nextSearch = started + DURATION + COOLDOWN;
        fragment.getNavigation().stop();
        SoundEvent sound = switch (kind) {
            case CRYING -> ModSounds.BACKGROUND_BABY_CRYING;
            case GONG -> ModSounds.SCRIPT_GONG_SOUND;
            case SUONA -> ModSounds.BACKGROUND_SUONA_MUSIC;
            case BECKON -> null;
        };
        if (sound != null) fragment.playSound(sound, 1.0F, 1.0F);
        if (kind == Kind.BECKON) target.sendMessage(Text.literal("§c体内的鬼在悸动"), true);
    }

    @Override
    public void tick() {
        if (target == null) return;
        fragment.getLookControl().lookAt(target, 30, 30);
        long elapsed = fragment.getWorld().getTime() - started;
        if (kind != Kind.BECKON && elapsed / 20 > pulse) {
            pulse++;
            float damage = (10 + pulse * 2) * fragment.percent() / 100.0F;
            for (PlayerEntity player : fragment.getWorld().getPlayers()) {
                if (affected(player)) FragmentRuleModules.strike(fragment, player, damage);
            }
        }
        if (elapsed < DURATION) return;
        float damage = fragment.getSpiritualDamage() * 5.0F;
        if (kind == Kind.CRYING) {
            for (PlayerEntity player : fragment.getWorld().getPlayers()) {
                if (affected(player)) FragmentRuleModules.strike(fragment, player, damage);
            }
        } else if (affected(target)) {
            if (kind == Kind.BECKON && PlayerEvents.hasOccupiedGhostSlot(target)) releaseDrivenGhost(target);
            else FragmentRuleModules.strike(fragment, target, damage);
        }
        stop();
    }

    @Override
    public void stop() {
        target = null;
    }

    private boolean affected(PlayerEntity player) {
        if (player.getWorld() != fragment.getWorld() || !player.isAlive() || !fragment.canTarget(player)) return false;
        if (kind == Kind.BECKON) {
            return fragment.squaredDistanceTo(player) <= 32 * 32
                    && !(player instanceof ServerPlayerEntity serverPlayer && GhostDomainManager.hasGanshiBrideGhost(player)
                    && AdvancementManager.hasAdvancement(serverPlayer, "smfs:become_aberration"));
        }
        return fragment.getBoundingBox().expand(36).intersects(player.getBoundingBox()) && !player.hasStatusEffect(ModEffects.DEAFNESS);
    }

    private void releaseDrivenGhost(PlayerEntity player) {
        ServerWorld world = (ServerWorld) fragment.getWorld();
        for (int slot = 0; slot < PlayerEvents.GHOST_SLOT_COUNT; slot++) {
            if (!PlayerEvents.isGhostSlotOccupied(player, slot)) continue;
            var item = PlayerEvents.getGhostSlotItem(player, slot);
            String ghostType = PlayerEvents.getGhostTypeInSlot(player, slot);
            var ghost = ghostType == null || FragmentContainment.percent(item) > 0 ? null : GhostUtils.createGhostEntityByType(ghostType, world);
            if (ghost != null) ghost.refreshPositionAndAngles(fragment.getX(), fragment.getY(), fragment.getZ(), fragment.getYaw(), 0);
            boolean released = ghost != null && world.spawnEntity(ghost);
            if (!released && !item.isEmpty()) {
                released = world.spawnEntity(new ItemEntity(world, fragment.getX(), fragment.getY(), fragment.getZ(), item.copy()));
            }
            if (released) {
                PlayerEvents.clearGhostSlot(player, slot);
                player.damage(ModDamageSources.ghost(world), 6.0F * fragment.percent() / 100.0F);
                GhostDomainManager.disableGhostDomain(player);
            }
            return;
        }
    }
}
