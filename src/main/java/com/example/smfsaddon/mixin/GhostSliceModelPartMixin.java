package com.example.smfsaddon.mixin;

import com.example.smfsaddon.client.GhostSliceCapture;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelPart.class)
public abstract class GhostSliceModelPartMixin {
    @Inject(method = "renderCuboids", at = @At("HEAD"))
    private void smfsaddon$selectPart(MatrixStack.Entry matrices, VertexConsumer buffer, int light, int overlay,
                                      float red, float green, float blue, float alpha, CallbackInfo info) {
        if (buffer instanceof GhostSliceCapture capture) {
            capture.selectBipedPart((ModelPart) (Object) this);
        }
    }
}
