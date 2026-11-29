package com.example.smfsaddon.dismember;

import com.xie.smfs.entity.GhostEntity;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;

import java.util.UUID;

public final class GhostLimbEffects {
    private static final UUID MOVEMENT_MODIFIER = UUID.fromString("6b0f6840-7ccd-45c7-b4f7-da92ffc7d240");
    private static final UUID ATTACK_MODIFIER = UUID.fromString("38eb8429-2750-41a0-abaf-c1e94b6f52e1");

    private GhostLimbEffects() {
    }

    public static int attackPenalty(int missingParts) {
        return Integer.bitCount(missingParts & GhostPart.ARM_MASK) * 25;
    }

    public static int movementPenalty(int missingParts) {
        return Integer.bitCount(missingParts & GhostPart.LEG_MASK) * 35;
    }

    public static int spiritualDamage(int baseDamage, int missingParts) {
        return (int) ((long) baseDamage * (100 - attackPenalty(missingParts)) / 100);
    }

    public static void updateAttributes(LivingEntity ghost, int missingParts) {
        if (ghost.getWorld().isClient()) {
            return;
        }
        applyPenalty(ghost, EntityAttributes.GENERIC_MOVEMENT_SPEED, MOVEMENT_MODIFIER,
                "smfsaddon.missing_legs", movementPenalty(missingParts));
        if (!(ghost instanceof GhostEntity)) {
            applyPenalty(ghost, EntityAttributes.GENERIC_ATTACK_DAMAGE, ATTACK_MODIFIER,
                    "smfsaddon.missing_arms", attackPenalty(missingParts));
        }
    }

    private static void applyPenalty(LivingEntity ghost, EntityAttribute attribute, UUID id, String name, int percent) {
        var instance = ghost.getAttributeInstance(attribute);
        if (instance != null) {
            instance.removeModifier(id);
            if (percent != 0) {
                instance.addTemporaryModifier(new EntityAttributeModifier(id, name, -percent / 100.0,
                        EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
            }
        }
    }
}
