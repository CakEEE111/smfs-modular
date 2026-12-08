package com.example.smfsaddon.dismember;

import com.example.smfsaddon.SmfsAddon;
import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.example.smfsaddon.entity.KakarotGhostEntity;
import com.example.smfsaddon.ghost.module.LingyiHost;
import com.example.smfsaddon.ghost.module.host.GhostEntityHost;
import com.xie.smfs.entity.GhostEntity;
import com.xie.smfs.entity.GhostMasterEntity;
import com.xie.smfs.event.GhostDeathHandler;
import com.xie.smfs.registry.ModEntities;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

public final class GhostDismemberment {
    static final String ORIGINAL_RULES_ENABLED = "SmfsAddonOriginalRulesEnabled";
    public static final TagKey<EntityType<?>> DISMEMBERABLE_GHOSTS = TagKey.of(RegistryKeys.ENTITY_TYPE,
            new Identifier(SmfsAddon.MOD_ID, "dismemberable_ghosts"));

    private GhostDismemberment() {
    }

    public static boolean supports(LivingEntity ghost) {
        return !(ghost instanceof PlayerEntity || ghost instanceof KakarotGhostEntity || ghost instanceof GhostFragmentEntity)
                && (ghost instanceof GhostEntity || ghost instanceof GhostMasterEntity || ghost instanceof GhostLimbState
                || (ghost instanceof LingyiHost host && host.capability(GhostEntityHost.class).isPresent())
                || ghost.getType().isIn(DISMEMBERABLE_GHOSTS));
    }

    public static int supportedParts(LivingEntity ghost) {
        return ghost.getType() == ModEntities.GHOST_SHADOW_HEAD ? GhostPart.HEAD_FRAGMENT.bit : GhostPart.LIMB_MASK;
    }

    public static void afterMediumAttack(LivingEntity ghost, PlayerEntity attacker) {
        afterMediumAttack(ghost, attacker, null, ItemStack.EMPTY);
    }

    public static NbtCompound snapshot(LivingEntity ghost) {
        if (!supports(ghost) || !ghost.isAlive() || ghost.isInvisible()) return null;
        NbtCompound original = new NbtCompound();
        ghost.saveSelfNbt(original);
        original.remove("Passengers");
        original.remove("Leash");
        original.remove("CoffinNail");
        if (ghost instanceof GhostEntity spirit) {
            original.putBoolean(ORIGINAL_RULES_ENABLED, spirit.isKillingRulesEnabled());
            if (spirit.hasCoffinNail()) original.putBoolean("IsSuppressed", false);
        }
        return original;
    }

    public static boolean damageAndCut(LivingEntity target, DamageSource source, float amount, PlayerEntity attacker,
                                       ItemStack weapon) {
        NbtCompound original = amount > 0 ? snapshot(target) : null;
        if (original == null) return target.damage(source, amount);

        float nonLethalDamage = Math.min(amount, Math.max(0, target.getHealth() - 1));
        boolean damaged = nonLethalDamage > 0 && target.damage(source, nonLethalDamage);
        return afterMediumAttack(target, attacker, original, weapon) || damaged;
    }

    public static boolean afterMediumAttack(LivingEntity ghost, PlayerEntity attacker, NbtCompound preCutSnapshot,
                                            ItemStack weapon) {
        if (!(ghost.getWorld() instanceof ServerWorld world) || !supports(ghost)
                || ghost.isRemoved() || !ghost.isAlive() || ghost.isInvisible()) {
            return false;
        }
        long seed = ghost.getRandom().nextLong();
        GhostCut cut = SpearCutSettings.read(weapon).resolve(seed);
        GhostFragmentEntity first = SmfsAddon.GHOST_FRAGMENT.create(world);
        GhostFragmentEntity second = SmfsAddon.GHOST_FRAGMENT.create(world);
        if (first == null || second == null) {
            return false;
        }
        var strike = ghost.getPos().subtract(attacker.getPos()).multiply(1, 0, 1).normalize();
        first.initializeFrom(ghost, seed, cut, false, strike);
        second.initializeFrom(ghost, seed, cut, true, strike);
        NbtCompound original = preCutSnapshot == null ? snapshot(ghost) : preCutSnapshot;
        FragmentRuleAllocation.assign(ghost, seed, first, second);
        first.linkFragment(second, original);
        second.linkFragment(first, original);
        if (!world.spawnEntity(first)) {
            return false;
        }
        if (!world.spawnEntity(second)) {
            first.discard();
            return false;
        }
        if (ghost instanceof GhostEntity spirit) GhostDeathHandler.markLegitimateRemoval(spirit);
        ghost.discard();
        attacker.sendMessage(Text.translatableWithFallback("message.smfsaddon.limb.split", "%s split into %s/%s fragments",
                ghost.getDisplayName(), GhostCut.percentText(cut.units(false)), GhostCut.percentText(cut.units(true)))
                .formatted(Formatting.GOLD), true);
        return true;
    }
}
