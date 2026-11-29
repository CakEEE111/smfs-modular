package com.example.smfsaddon.client;

import com.example.smfsaddon.dismember.GhostPart;
import com.xie.smfs.api.CustomGhostModelProvider;
import com.xie.smfs.entity.other.GhostSlaveEntity;
import com.xie.smfs.entity.other.PlayerGhostEntity;
import com.xie.smfs.registry.ModEntities;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;

import java.util.List;
import java.util.Map;

public record GhostLimbModel(List<String> leftArm, List<String> rightArm, List<String> leftLeg, List<String> rightLeg,
                             List<String> headFragment) {
    public enum Leg { NONE, LEFT, RIGHT }

    private static final GhostLimbModel STANDARD = limbs("LeftArm", "RightArm", "LeftLeg", "RightLeg");
    private static final GhostLimbModel PIJIAGU_BRIDE = limbs(List.of("arm_l_g", "hands_g"), List.of("arm_r_g"),
            List.of("leg_l_g"), List.of("leg_r_g"));
    private static final Map<Identifier, GhostLimbModel> MODELS = Map.of(
            new Identifier("smfs", "geo/ghost_merchant.geo.json"), limbs("left_arm", "right_arm", "left_leg", "right_leg2"),
            new Identifier("smfs", "geo/ghost_pressure.geo.json"), limbs("leftsss", "rightsss", "leftttt", "rightttt"),
            new Identifier("smfs", "geo/luo_qian_ghost.geo.json"), limbs("leftarm", "rightarm", "leftleg", "rightleg"),
            new Identifier("smfs", "geo/ghost_shadow_head.json"),
            new GhostLimbModel(List.of(), List.of(), List.of(), List.of(), List.of("bone4")),
            new Identifier("smfsaddon", "geo/entity/pijiagu_bone.geo.json"), limbs("arm_l_g", "arm_r_g", "thigh_l_g", "thigh_r_g"),
            new Identifier("smfsaddon", "geo/entity/pijiagu_groom.geo.json"), limbs("arm_l_g", "arm_r_g", "leg_l_g", "leg_r_g"),
            new Identifier("smfsaddon", "geo/entity/pijiagu_skin.geo.json"), PIJIAGU_BRIDE,
            new Identifier("smfsaddon", "geo/entity/pijiagu_bride.geo.json"), PIJIAGU_BRIDE,
            new Identifier("smfsaddon", "geo/entity/pijiagu_union.geo.json"),
            limbs(List.of("arm_f_l_g", "arm_b_l_g"), List.of("arm_f_r_g", "arm_b_r_g"), List.of("leg_l_g"), List.of("leg_r_g")),
            new Identifier("smfsaddon", "geo/entity/pijiagu_hall.geo.json"),
            limbs(List.of("arm_l_g2", "hands_g", "arm_l_g", "u_arm_f_l_g", "u_arm_b_l_g"),
                    List.of("arm_r_g2", "arm_r_g", "u_arm_f_r_g", "u_arm_b_r_g"),
                    List.of("leg_l_g", "leg_l_g2", "u_leg_l_g"), List.of("leg_r_g", "leg_r_g2", "u_leg_r_g")));

    private static GhostLimbModel limbs(String leftArm, String rightArm, String leftLeg, String rightLeg) {
        return limbs(List.of(leftArm), List.of(rightArm), List.of(leftLeg), List.of(rightLeg));
    }

    private static GhostLimbModel limbs(List<String> leftArm, List<String> rightArm, List<String> leftLeg, List<String> rightLeg) {
        return new GhostLimbModel(leftArm, rightArm, leftLeg, rightLeg, List.of());
    }

    @SuppressWarnings("unchecked")
    public static Identifier resource(GeoModel<?> model, GeoAnimatable ghost) {
        return ((GeoModel<GeoAnimatable>) model).getModelResource(ghost);
    }

    public static GhostLimbModel forResource(Identifier model) {
        return MODELS.getOrDefault(model, STANDARD);
    }

    public static boolean isBiped(LivingEntity ghost) {
        return ghost instanceof PlayerGhostEntity || ghost instanceof GhostSlaveEntity;
    }

    public static float scale(LivingEntity ghost) {
        if (isBiped(ghost)) {
            return 1.2F;
        }
        if (ghost instanceof CustomGhostModelProvider provider) {
            return provider.getScale();
        }
        if (ghost.getType() == ModEntities.GHOST_PRESSURE) {
            return 0.45F;
        }
        if (ghost.getType() == ModEntities.LUO_QIAN_GHOST) {
            return 1.5F;
        }
        if (ghost.getType() == ModEntities.GHOST_SHADOW_HEAD) {
            return 2.0F;
        }
        return 1.0F;
    }

    public List<String> roots(GhostPart part) {
        return switch (part) {
            case LEFT_ARM -> leftArm;
            case RIGHT_ARM -> rightArm;
            case LEFT_LEG -> leftLeg;
            case RIGHT_LEG -> rightLeg;
            case HEAD_FRAGMENT -> headFragment;
        };
    }

    public boolean isMissing(String bone, int mask) {
        return (GhostPart.LEFT_ARM.isMissing(mask) && leftArm.contains(bone))
                || (GhostPart.RIGHT_ARM.isMissing(mask) && rightArm.contains(bone))
                || (GhostPart.LEFT_LEG.isMissing(mask) && leftLeg.contains(bone))
                || (GhostPart.RIGHT_LEG.isMissing(mask) && rightLeg.contains(bone))
                || (GhostPart.HEAD_FRAGMENT.isMissing(mask) && headFragment.contains(bone));
    }

    public Leg leg(String bone) {
        if (leftLeg.contains(bone)) return Leg.LEFT;
        if (rightLeg.contains(bone)) return Leg.RIGHT;
        return Leg.NONE;
    }
}
