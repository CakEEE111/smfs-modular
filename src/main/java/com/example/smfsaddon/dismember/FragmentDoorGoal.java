package com.example.smfsaddon.dismember;

import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.xie.smfs.common.events.PlayerEvents;
import com.xie.smfs.damage.ModDamageSources;
import com.xie.smfs.registry.ModEffects;
import com.xie.smfs.registry.ModSounds;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

public final class FragmentDoorGoal extends Goal {
    private static final int SEARCH_RANGE = 32;
    private static final int HEARING_RANGE = 10;
    private static final int ATTACK_DELAY = 30;
    private static final int KNOCK_COOLDOWN = 200;
    private final GhostFragmentEntity fragment;
    private final BooleanSupplier enabled;
    private final boolean knocking;
    private long nextSearch;
    private long expires;
    private long attackAt;
    private BlockPos door;
    private List<UUID> listeners = List.of();

    public FragmentDoorGoal(GhostFragmentEntity fragment, BooleanSupplier enabled, boolean knocking) {
        this.fragment = fragment;
        this.enabled = enabled;
        this.knocking = knocking;
        setControls(EnumSet.of(Control.MOVE));
    }

    @Override
    public boolean canStart() {
        if (!(fragment.getWorld() instanceof ServerWorld world) || !canUseRule() || world.getTime() < nextSearch) return false;
        nextSearch = world.getTime() + 40;
        if (world.getPlayers().stream().noneMatch(player -> canHear(player)
                && fragment.squaredDistanceTo(player) <= SEARCH_RANGE * SEARCH_RANGE)) return false;
        door = findDoor(world, fragment.getBlockPos());
        return knocking || door != null;
    }

    @Override
    public void start() {
        ServerWorld world = (ServerWorld) fragment.getWorld();
        expires = world.getTime() + 600;
        if (door == null && knocking) door = placeDoor(world);
        if (door == null || door.isWithinDistance(fragment.getPos(), 3.0)) return;
        var navigation = fragment.getNavigation();
        navigation.startMovingAlong(navigation.findPathTo(door, 1), 1.0);
    }

    @Override
    public boolean shouldContinue() {
        return canUseRule() && (attackAt != 0 || fragment.getWorld().getTime() < expires);
    }

    @Override
    public void stop() {
        door = null;
        attackAt = 0;
        listeners = List.of();
        fragment.getNavigation().stop();
    }

    @Override
    public void tick() {
        ServerWorld world = (ServerWorld) fragment.getWorld();
        if (attackAt != 0) {
            if (world.getTime() >= attackAt) {
                attackListener(world);
                stop();
                expires = 0;
            }
            return;
        }
        if (door != null && !door.isWithinDistance(fragment.getPos(), 3.0)) {
            if (!fragment.getNavigation().isIdle()) return;
            if (knocking) door = placeDoor(world);
        }
        if (door != null && !isUsableDoor(world.getBlockState(door))) door = knocking ? placeDoor(world) : null;
        if (knocking) {
            knock(world);
        } else {
            openAndStrike(world);
            stop();
            expires = 0;
        }
    }

    private void openAndStrike(ServerWorld world) {
        if (door == null) return;
        BlockState state = world.getBlockState(door);
        if (!(state.getBlock() instanceof DoorBlock block)) return;
        block.setOpen(fragment, world, state, door, true);
        for (PlayerEntity player : world.getPlayers()) {
            if (new net.minecraft.util.math.Box(door).expand(16).intersects(player.getBoundingBox())) {
                FragmentRuleModules.strike(fragment, player, fragment.getSpiritualDamage() * 2.0F);
            }
        }
        nextSearch = world.getTime() + 40;
    }

    private void knock(ServerWorld world) {
        fragment.getNavigation().stop();
        BlockPos knockPos = door == null ? fragment.getBlockPos() : door;
        Vec3d center = Vec3d.ofCenter(knockPos);
        world.playSound(null, knockPos, ModSounds.KNOCKING_SOUND, SoundCategory.HOSTILE, 1.5F, 1.0F);
        if (door != null) {
            BlockState state = world.getBlockState(door);
            if (state.getBlock() instanceof DoorBlock block) block.setOpen(fragment, world, state, door, true);
        }
        List<UUID> heard = new ArrayList<>();
        for (PlayerEntity player : world.getPlayers()) {
            if (!canHear(player) || player.squaredDistanceTo(center) > HEARING_RANGE * HEARING_RANGE) continue;
            player.addStatusEffect(new StatusEffectInstance(ModEffects.GHOST_KNOCK, 3600), fragment);
            heard.add(player.getUuid());
        }
        listeners = heard;
        attackAt = world.getTime() + ATTACK_DELAY;
        nextSearch = world.getTime() + KNOCK_COOLDOWN;
    }

    private void attackListener(ServerWorld world) {
        PlayerEntity target = world.getPlayers().stream()
                .filter(player -> listeners.contains(player.getUuid()) && canHear(player) && player.hasStatusEffect(ModEffects.GHOST_KNOCK)
                        && fragment.squaredDistanceTo(player) <= SEARCH_RANGE * SEARCH_RANGE)
                .min(Comparator.comparingDouble(fragment::squaredDistanceTo)).orElse(null);
        int damage = fragment.getSpiritualDamage();
        if (target != null && damage > 0) {
            var source = fragment.getDamageSources().create(ModDamageSources.GHOST, fragment);
            PlayerEvents.handleSpiritDamage(target, damage, damage, source);
        }
    }

    private boolean canHear(PlayerEntity player) {
        return player.isAlive() && fragment.canTarget(player) && (!knocking || !player.hasStatusEffect(ModEffects.DEAFNESS));
    }

    private boolean canUseRule() {
        return enabled.getAsBoolean() && !fragment.isTumbling() && fragment.getTarget() == null;
    }

    private BlockPos placeDoor(ServerWorld world) {
        BlockState state = Blocks.OAK_DOOR.getDefaultState();
        for (Direction direction : Direction.Type.HORIZONTAL) {
            BlockPos pos = fragment.getBlockPos().offset(direction);
            if (!world.isInBuildLimit(pos.up()) || !world.getWorldBorder().contains(pos)
                    || !world.isAir(pos) || !world.isAir(pos.up()) || !state.canPlaceAt(world, pos)) continue;
            world.setBlockState(pos, state, Block.NOTIFY_LISTENERS);
            world.setBlockState(pos.up(), state.with(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.NOTIFY_ALL);
            return pos;
        }
        return null;
    }

    private boolean isUsableDoor(BlockState state) {
        return state.getBlock() instanceof DoorBlock && state.get(DoorBlock.HALF) == DoubleBlockHalf.LOWER
                && (knocking || !state.get(DoorBlock.OPEN));
    }

    private BlockPos findDoor(ServerWorld world, BlockPos center) {
        int minX = center.getX() - SEARCH_RANGE;
        int maxX = center.getX() + SEARCH_RANGE;
        int minY = Math.max(world.getBottomY(), center.getY() - SEARCH_RANGE);
        int maxY = Math.min(world.getTopY() - 1, center.getY() + SEARCH_RANGE);
        int minZ = center.getZ() - SEARCH_RANGE;
        int maxZ = center.getZ() + SEARCH_RANGE;
        BlockPos nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
            for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
                var chunk = world.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (int sectionY = minY >> 4; sectionY <= maxY >> 4; sectionY++) {
                    ChunkSection section = chunk.getSection(world.sectionCoordToIndex(sectionY));
                    if (!section.hasAny(this::isUsableDoor)) continue;
                    for (BlockPos pos : BlockPos.iterate(Math.max(minX, chunkX << 4), Math.max(minY, sectionY << 4),
                            Math.max(minZ, chunkZ << 4), Math.min(maxX, (chunkX << 4) + 15),
                            Math.min(maxY, (sectionY << 4) + 15), Math.min(maxZ, (chunkZ << 4) + 15))) {
                        double distance = center.getSquaredDistance(pos);
                        if (distance < nearestDistance && isUsableDoor(chunk.getBlockState(pos))) {
                            nearest = pos.toImmutable();
                            nearestDistance = distance;
                        }
                    }
                }
            }
        }
        return nearest;
    }
}
