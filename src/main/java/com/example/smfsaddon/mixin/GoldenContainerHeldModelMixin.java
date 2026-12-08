package com.example.smfsaddon.mixin;

import com.example.smfsaddon.client.GoldenContainerHeldModel;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.xie.smfs.registry.ModItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemRenderer.class)
public abstract class GoldenContainerHeldModelMixin {
    @WrapMethod(method = "renderItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;IILnet/minecraft/client/render/model/BakedModel;)V")
    private void smfsaddon$renderGoldenContainer(ItemStack stack, ModelTransformationMode mode, boolean leftHanded,
            MatrixStack matrices, VertexConsumerProvider consumers, int light, int overlay, BakedModel model,
            Operation<Void> original) {
        if (!stack.isOf(ModItems.GOLDEN_CONTAINER) || !(mode.isFirstPerson()
                || mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND)) {
            original.call(stack, mode, leftHanded, matrices, consumers, light, overlay, model);
            return;
        }
        var client = MinecraftClient.getInstance();
        var manager = client.getBakedModelManager();
        BakedModel body = manager.getModel(GoldenContainerHeldModel.ID);
        BakedModel lid = manager.getModel(GoldenContainerHeldModel.LID_ID);
        if (body == manager.getMissingModel() || lid == manager.getMissingModel()) {
            original.call(stack, mode, leftHanded, matrices, consumers, light, overlay, model);
            return;
        }
        var pose = client.world == null ? GoldenContainerHeldModel.Pose.CLOSED
                : GoldenContainerHeldModel.pose(stack, client.world.getTime(), client.getTickDelta());
        matrices.push();
        try {
            body.getTransformation().getTransformation(mode).apply(leftHanded, matrices);
            pose.applyBox(matrices);
            original.call(stack, ModelTransformationMode.NONE, leftHanded, matrices, consumers, light, overlay, body);
            pose.applyLid(matrices);
            original.call(stack, ModelTransformationMode.NONE, leftHanded, matrices, consumers, light, overlay, lid);
        } finally {
            matrices.pop();
        }
    }
}
