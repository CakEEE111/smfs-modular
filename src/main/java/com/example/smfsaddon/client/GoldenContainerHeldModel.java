package com.example.smfsaddon.client;

import com.example.smfsaddon.SmfsAddon;
import com.xie.smfs.item.GoldenContainerItem;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.util.ModelIdentifier;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

public final class GoldenContainerHeldModel {
    public static final ModelIdentifier ID = new ModelIdentifier(new Identifier(SmfsAddon.MOD_ID, "golden_container_held"), "inventory");
    public static final ModelIdentifier LID_ID = new ModelIdentifier(new Identifier(SmfsAddon.MOD_ID, "golden_container_held_lid"), "inventory");
    private static final int IMPACT_PERIOD = 120;
    private static final float IMPACT_DURATION = 12;
    private static final float HINGE_Y = 9.45f / 16 - 0.5f;
    private static final float HINGE_Z = 2.74f / 16 - 0.5f;

    private GoldenContainerHeldModel() {
    }

    public static void register() {
        ModelLoadingPlugin.register(context -> context.addModels(ID, LID_ID));
    }

    public static Pose pose(ItemStack stack, long tick, float tickDelta) {
        if (stack.getNbt() == null || !GoldenContainerItem.hasGhost(stack)) return Pose.CLOSED;
        long cycle = Math.floorDiv(tick, IMPACT_PERIOD);
        int variation = MathHelper.idealHash(Long.hashCode(cycle) ^ System.identityHashCode(stack));
        float age = Math.floorMod(tick, IMPACT_PERIOD) + tickDelta - (4 + (variation & 63));
        if (age <= 0 || age >= IMPACT_DURATION) return Pose.CLOSED;

        float strength = 0.8f + ((variation >>> 8) & 7) * 0.04f;
        float direction = (variation & 128) == 0 ? 1 : -1;
        float kick = pulse(age, 0, 0.85f, 2.5f) + 0.65f * pulse(age, 3.4f, 0.75f, 3.1f)
                + 0.27f * pulse(age, 7.2f, 0.7f, 2.2f);
        float decay = Math.min(age, 1) * (1 - age / IMPACT_DURATION);
        float oscillation = (0.55f * kick + 0.45f * MathHelper.sin(age * 2.1f) * decay) * strength;
        float lid = (variation & 64) == 0 ? 0 : strength * (11 * pulse(age, 2.9f, 1.1f, 3.6f)
                + 2.2f * pulse(age, 7.7f, 0.7f, 1.9f));
        return new Pose(oscillation * direction * 0.023f, kick * strength * 0.029f,
                oscillation * direction * 4.5f, lid);
    }

    private static float pulse(float age, float start, float rise, float fall) {
        float elapsed = age - start;
        float progress = MathHelper.clamp(elapsed < rise ? elapsed / rise : 1 - (elapsed - rise) / fall, 0, 1);
        return progress * progress * (3 - 2 * progress);
    }

    public record Pose(float sideways, float upwards, float roll, float lidDegrees) {
        public static final Pose CLOSED = new Pose(0, 0, 0, 0);

        public void applyBox(MatrixStack matrices) {
            if (this == CLOSED) return;
            matrices.translate(sideways, upwards, 0);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
        }

        public void applyLid(MatrixStack matrices) {
            if (lidDegrees > 0) {
                matrices.multiply(RotationAxis.NEGATIVE_X.rotationDegrees(lidDegrees), 0, HINGE_Y, HINGE_Z);
            }
        }
    }
}
