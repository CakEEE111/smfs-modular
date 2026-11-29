package com.example.smfsaddon.network;

import com.example.smfsaddon.SmfsAddon;
import com.example.smfsaddon.dismember.FragmentAbilities;
import com.xie.smfs.common.events.PlayerEvents;
import com.xie.smfs.damage.ModDamageSources;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 「皮」与「骨」的驾驭技能。
 *
 * <h2>皮 · 两个动作</h2>
 * <ul>
 *   <li><b>贴面</b>（V）：把一层皮糊到目标脸上 —— 失明 + 缓慢，皮替你挡下伤害</li>
 *   <li><b>裹</b>（G）：把自己裹起来 —— 抗性、清除灼烧与中毒，但走不快</li>
 * </ul>
 *
 * <h2>骨 · 两个动作</h2>
 * <ul>
 *   <li><b>立骨</b>（V）：脚下长出骨刺 —— 伤害 + 缓慢，残血的直接折断（虚弱）</li>
 *   <li><b>跪</b>（G）：范围内所有人被按住肩 —— 站不起来</li>
 * </ul>
 */
public final class PetSkillPacket {

    public static final Identifier ID = new Identifier(SmfsAddon.MOD_ID, "pet_skill");

    public static final byte SKIN_V = 0;
    public static final byte SKIN_G = 1;
    public static final byte BONE_V = 2;
    public static final byte BONE_G = 3;

    /** 每个动作的冷却（tick） */
    private static final int[] COOLDOWN = {160, 400, 140, 500};

    private static final Map<UUID, long[]> LAST_USE = new HashMap<>();

    private PetSkillPacket() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(ID, (server, player, handler, buf, sender) -> {
            byte action = buf.readByte();
            server.execute(() -> handle(player, action));
        });
    }

    public static void sendFromClient(byte action) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(action);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(ID, buf);
    }

    private static void handle(ServerPlayerEntity player, byte action) {
        if (action < SKIN_V || action > BONE_G) {
            return;
        }
        String need = (action <= SKIN_G) ? "pijiagu_skin" : "pijiagu_bone";
        if (!PlayerEvents.hasGhostType(player, need)) {
            return;
        }
        long now = player.getWorld().getTime();
        float strength = FragmentAbilities.fraction(player, need);
        long[] last = LAST_USE.computeIfAbsent(player.getUuid(), k -> new long[4]);
        if (now - last[action] < COOLDOWN[action] / strength) {
            return;
        }
        last[action] = now;

        if (!(player.getWorld() instanceof ServerWorld world)) {
            return;
        }
        switch (action) {
            case SKIN_V -> faceWrap(world, player, strength);
            case SKIN_G -> selfWrap(player, strength);
            case BONE_V -> boneSpike(world, player, strength);
            default -> forceKneel(world, player, strength);
        }
    }

    // ---------------------------------------------------------------- 皮

    /** 贴面：失明 + 缓慢，皮替你挡一下 */
    private static void faceWrap(ServerWorld world, ServerPlayerEntity player, float strength) {
        LivingEntity target = nearest(world, player, 8.0D * strength);
        if (target == null) {
            player.sendMessage(Text.literal("§7没有可以贴上去的脸。"), true);
            return;
        }
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, Math.round(100 * strength), 0, false, false, false));
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, Math.round(80 * strength), 1, false, false, false));
        if (target instanceof ServerPlayerEntity targetPlayer) {
            PlayerEvents.handleSpiritDamage(targetPlayer, 40.0F * strength, 40.0F * strength,
                    ModDamageSources.ghost(world));
        } else {
            target.damage(ModDamageSources.ghost(world), 6.0F * strength);
        }
        // 皮替你挡
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, Math.round(60 * strength), 1, false, false, true));
        player.sendMessage(Text.literal("§d你的皮贴在了它脸上。"), true);
    }

    /** 裹：自保 */
    private static void selfWrap(ServerPlayerEntity player, float strength) {
        int duration = Math.round(160 * strength);
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, duration, 2, false, false, true));
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, duration, 0, false, false, false));
        player.removeStatusEffect(StatusEffects.POISON);
        player.removeStatusEffect(StatusEffects.WITHER);
        player.extinguish();
        player.sendMessage(Text.literal("§d你把自己裹了起来。"), true);
    }

    // ---------------------------------------------------------------- 骨

    /** 立骨：脚下骨刺 */
    private static void boneSpike(ServerWorld world, ServerPlayerEntity player, float strength) {
        double radius = 5.0D * strength;
        Box area = player.getBoundingBox().expand(radius);
        int hit = 0;
        for (LivingEntity entity : world.getEntitiesByClass(LivingEntity.class, area,
                e -> e != player && e.isAlive() && !(e instanceof HostileEntity && !isHostileTarget(e)))) {
            if (entity.squaredDistanceTo(player) > radius * radius) {
                continue;
            }
            if (entity instanceof ServerPlayerEntity targetPlayer) {
                PlayerEvents.handleSpiritDamage(targetPlayer, 60.0F * strength, 60.0F * strength,
                        ModDamageSources.ghost(world));
            } else {
                entity.damage(ModDamageSources.ghost(world), 8.0F * strength);
            }
            entity.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, Math.round(60 * strength), 2, false, false, false));
            if (entity.getHealth() / entity.getMaxHealth() < 0.3F * strength) {
                entity.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, Math.round(120 * strength), 2, false, false, false));
            }
            hit++;
        }
        player.sendMessage(Text.literal(hit > 0
                ? "§f骨从他们脚下长了出来。（" + hit + "）"
                : "§7没有踩到骨的地方。"), true);
    }

    /** 跪：站不起来 */
    private static void forceKneel(ServerWorld world, ServerPlayerEntity player, float strength) {
        Box area = player.getBoundingBox().expand(7.0D * strength);
        int duration = Math.round(40 * strength);
        int hit = 0;
        for (LivingEntity entity : world.getEntitiesByClass(LivingEntity.class, area,
                e -> e != player && e.isAlive())) {
            if (entity instanceof ServerPlayerEntity targetPlayer) {
                PlayerEvents.handleSpiritDamage(targetPlayer, 30.0F * strength, 30.0F * strength,
                        ModDamageSources.ghost(world));
                targetPlayer.addStatusEffect(new StatusEffectInstance(
                        StatusEffects.SLOWNESS, duration, 255, false, false, false));
                UnionFxPacket.send(targetPlayer, UnionFxPacket.SEATED, duration);
            } else {
                entity.addStatusEffect(new StatusEffectInstance(
                        StatusEffects.SLOWNESS, duration, 6, false, false, false));
            }
            hit++;
        }
        player.sendMessage(Text.literal(hit > 0 ? "§f『都跪下。』" : "§7没有人需要跪。"), true);
    }

    private static boolean isHostileTarget(LivingEntity entity) {
        return entity instanceof net.minecraft.entity.mob.Monster;
    }

    /** 视线方向最近的活体 */
    private static LivingEntity nearest(ServerWorld world, ServerPlayerEntity player, double range) {
        Vec3d look = player.getRotationVec(1.0F);
        LivingEntity best = null;
        double bestScore = 0.55D;         // 必须大致在正前方
        for (LivingEntity entity : world.getEntitiesByClass(LivingEntity.class,
                player.getBoundingBox().expand(range), e -> e != player && e.isAlive())) {
            Vec3d dir = entity.getPos().add(0, entity.getHeight() * 0.5, 0)
                    .subtract(player.getEyePos());
            if (dir.length() > range) {
                continue;
            }
            double dot = dir.normalize().dotProduct(look);
            if (dot > bestScore) {
                bestScore = dot;
                best = entity;
            }
        }
        return best;
    }
}
