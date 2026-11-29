package com.example.smfsaddon.mixin;

import com.example.smfsaddon.client.GhostLimbModel;
import com.example.smfsaddon.client.GhostFragmentRenderer;
import com.example.smfsaddon.dismember.GhostLimbState;
import com.example.smfsaddon.dismember.GhostPart;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BipedEntityModel.class)
public abstract class BipedGhostLimbRendererMixin {
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftLeg;
    @Shadow @Final public ModelPart rightLeg;

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void smfsaddon$applyMissingParts(LivingEntity ghost, float limbAngle, float limbDistance, float animationProgress,
                                            float headYaw, float headPitch, CallbackInfo info) {
        if (GhostLimbModel.isBiped(ghost) && ghost instanceof GhostLimbState state) {
            int missingParts = GhostFragmentRenderer.renderMask(ghost, state.smfsaddon$missingParts());
            leftArm.visible = !GhostPart.LEFT_ARM.isMissing(missingParts);
            rightArm.visible = !GhostPart.RIGHT_ARM.isMissing(missingParts);
            leftLeg.visible = !GhostPart.LEFT_LEG.isMissing(missingParts);
            rightLeg.visible = !GhostPart.RIGHT_LEG.isMissing(missingParts);
            if ((Object) this instanceof PlayerEntityModel<?> playerModel) {
                playerModel.leftPants.visible = leftLeg.visible;
                playerModel.rightPants.visible = rightLeg.visible;
            }
        }
        GhostFragmentRenderer.captureBipedLegs(ghost, leftLeg, rightLeg);
        if ((Object) this instanceof PlayerEntityModel<?> playerModel) {
            GhostFragmentRenderer.captureBipedLegs(ghost, playerModel.leftPants, playerModel.rightPants);
        }
    }
}
