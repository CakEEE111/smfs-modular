package com.example.smfsaddon.mixin;

import com.example.smfsaddon.client.GhostLimbModel;
import com.example.smfsaddon.client.GhostFragmentRenderer;
import com.example.smfsaddon.client.GhostSliceCapture;
import com.example.smfsaddon.dismember.GhostLimbState;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

@Mixin(value = GeoEntityRenderer.class, remap = false)
public abstract class GhostLimbRendererMixin {
    private static final String RENDER_BONE = "renderRecursively(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/entity/Entity;Lsoftware/bernie/geckolib/cache/object/GeoBone;Lnet/minecraft/client/render/RenderLayer;Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/client/render/VertexConsumer;ZFIIFFFF)V";
    private static final String RENDER_CUBES = "Lsoftware/bernie/geckolib/renderer/GeoEntityRenderer;renderCubesOfBone(Lnet/minecraft/client/util/math/MatrixStack;Lsoftware/bernie/geckolib/cache/object/GeoBone;Lnet/minecraft/client/render/VertexConsumer;IIFFFF)V";

    @Shadow public abstract GeoModel<?> getGeoModel();

    @Inject(method = RENDER_BONE, at = @At("HEAD"), cancellable = true, remap = true)
    private void smfsaddon$skipMissingPart(MatrixStack matrices, Entity entity, GeoBone bone, RenderLayer layer,
                                           VertexConsumerProvider buffers, VertexConsumer buffer, boolean rerender,
                                           float tickDelta, int light, int overlay, float red, float green,
                                           float blue, float alpha, CallbackInfo info) {
        if (entity instanceof GeoAnimatable ghost && entity instanceof GhostLimbState state) {
            int missingParts = GhostFragmentRenderer.renderMask(entity, state.smfsaddon$missingParts());
            if (missingParts == 0) {
                return;
            }
            var model = GhostLimbModel.forResource(GhostLimbModel.resource(getGeoModel(), ghost));
            if (model.isMissing(bone.getName(), missingParts)) {
                info.cancel();
            }
        }
    }

    @Inject(method = RENDER_BONE, at = @At(value = "INVOKE", target = RENDER_CUBES), remap = true)
    private void smfsaddon$beginSliceBone(MatrixStack matrices, Entity entity, GeoBone bone, RenderLayer layer,
                                          VertexConsumerProvider buffers, VertexConsumer buffer, boolean rerender,
                                          float tickDelta, int light, int overlay, float red, float green,
                                          float blue, float alpha, CallbackInfo info) {
        if (!rerender && buffer instanceof GhostSliceCapture capture) {
            capture.beginCubes();
        }
    }

    @Inject(method = RENDER_BONE, at = @At(value = "INVOKE", target = RENDER_CUBES, shift = At.Shift.AFTER), remap = true)
    private void smfsaddon$finishSliceBone(MatrixStack matrices, Entity entity, GeoBone bone, RenderLayer layer,
                                           VertexConsumerProvider buffers, VertexConsumer buffer, boolean rerender,
                                           float tickDelta, int light, int overlay, float red, float green,
                                           float blue, float alpha, CallbackInfo info) {
        if (!rerender && buffer instanceof GhostSliceCapture capture) {
            capture.endGeoBone(bone);
        }
    }
}
