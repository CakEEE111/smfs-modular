package com.example.smfsaddon.mixin;

import com.example.smfsaddon.client.GhostSliceCapture;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelPart.Cuboid.class)
public abstract class GhostSliceCuboidMixin {
    @Inject(method = "renderCuboid", at = @At("HEAD"))
    private void smfsaddon$beginCapture(MatrixStack.Entry matrices, VertexConsumer buffer, int light, int overlay,
                                       float red, float green, float blue, float alpha, CallbackInfo info) {
        if (buffer instanceof GhostSliceCapture capture) {
            capture.beginCubes();
        }
    }

    @Inject(method = "renderCuboid", at = @At("RETURN"))
    private void smfsaddon$finishCapture(MatrixStack.Entry matrices, VertexConsumer buffer, int light, int overlay,
                                        float red, float green, float blue, float alpha, CallbackInfo info) {
        if (buffer instanceof GhostSliceCapture capture) {
            capture.endCuboid();
        }
    }
}
