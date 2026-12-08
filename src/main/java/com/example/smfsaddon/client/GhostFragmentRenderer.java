package com.example.smfsaddon.client;

import com.example.smfsaddon.SmfsAddon;
import com.example.smfsaddon.client.GhostLimbModel.Leg;
import com.example.smfsaddon.dismember.GhostCut;
import com.example.smfsaddon.dismember.GhostDismemberment;
import com.example.smfsaddon.entity.GhostFragmentEntity;
import com.xie.smfs.entity.GhostEntity;
import com.xie.smfs.entity.other.PlayerGhostEntity;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.WeakHashMap;

public final class GhostFragmentRenderer extends EntityRenderer<GhostFragmentEntity> {
    private static final Identifier SECTION_TEXTURE = new Identifier(SmfsAddon.MOD_ID, "ghost_slice_section");
    private static final GhostSliceCapture DISCARD = new GhostSliceCapture(false, null);
    private static CaptureSession captureSession;
    private static boolean textureReady;

    private final Map<GhostFragmentEntity, Optional<Snapshot>> models = new WeakHashMap<>();

    public GhostFragmentRenderer(EntityRendererFactory.Context context) {
        super(context);
        shadowRadius = 0.2f;
    }

    public static int renderMask(Entity ghost, int currentMask) {
        return captureSession != null && ghost == captureSession.ghost() ? captureSession.mask() : currentMask;
    }

    public static void captureBipedLegs(LivingEntity ghost, ModelPart left, ModelPart right) {
        if (captureSession != null && ghost == captureSession.ghost()) captureSession.collector().labelBipedLegs(left, right);
    }

    @Override
    public Identifier getTexture(GhostFragmentEntity entity) {
        return SECTION_TEXTURE;
    }

    @Override
    public void render(GhostFragmentEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider buffers, int light) {
        NbtCompound appearance = entity.appearance();
        if (appearance.isEmpty()) return;
        Snapshot snapshot = models.computeIfAbsent(entity, fragment -> Optional.ofNullable(rebuild(fragment))).orElse(null);
        matrices.push();
        if (snapshot == null) {
            float width = entity.getWidth();
            matrices.translate(-width * 0.5, 0, -width * 0.5);
            matrices.scale(width, entity.getHeight(), width);
            MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(Blocks.NETHER_WART_BLOCK.getDefaultState(),
                    matrices, buffers, light, OverlayTexture.DEFAULT_UV);
        } else {
            if (!textureReady) registerSectionTexture();
            GhostFragmentPose pose = appearance.getBoolean("Positive") ? snapshot.positive() : snapshot.negative();
            GhostSliceMesh.Piece piece = pose.piece();
            boolean tumbling = entity.isTumbling();
            Quaternionf rotation;
            if (tumbling) {
                Vec3d axis = snapshot.split().normal().crossProduct(new Vec3d(0, 1, 0)).normalize();
                if (axis.lengthSquared() < 0.01) axis = pose.leftAxis();
                rotation = RotationAxis.of(axis.toVector3f()).rotationDegrees(entity.roll(tickDelta));
            } else {
                float bodyYaw = MathHelper.lerpAngleDegrees(tickDelta, entity.prevBodyYaw, entity.bodyYaw);
                rotation = RotationAxis.POSITIVE_Y.rotationDegrees(appearance.getFloat("BodyYaw") - bodyYaw)
                        .mul(pose.standingTilt());
            }
            GhostFragmentPose.Frame frame = pose.frame(rotation, entity.limbAnimator.getPos(tickDelta),
                    tumbling ? 0 : entity.limbAnimator.getSpeed(tickDelta));
            Vec3d pivot = piece.pivot();
            matrices.translate(0, -frame.floor(), 0);
            matrices.multiply(rotation);
            matrices.translate(-pivot.x, -pivot.y, -pivot.z);
            drawFaces(piece.skin(), frame, matrices, buffers.getBuffer(RenderLayer.getEntityTranslucent(snapshot.texture)), light);
            drawFaces(piece.section(), frame, matrices, buffers.getBuffer(RenderLayer.getEntityTranslucent(SECTION_TEXTURE)), light);
        }
        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, buffers, light);
    }

    private static Snapshot rebuild(GhostFragmentEntity fragment) {
        NbtCompound appearance = fragment.appearance();
        Identifier type = Identifier.tryParse(appearance.getString("Type"));
        if (type == null) return null;
        Entity template = Registries.ENTITY_TYPE.getOrEmpty(type).map(entry -> entry.create(fragment.getWorld())).orElse(null);
        if (!(template instanceof LivingEntity ghost) || !GhostDismemberment.supports(ghost)) return null;
        float bodyYaw = appearance.getFloat("BodyYaw");
        float pitch = appearance.getFloat("Pitch");
        float headYaw = appearance.getFloat("HeadYaw");
        ghost.refreshPositionAndAngles(0, 0, 0, bodyYaw, pitch);
        ghost.prevBodyYaw = ghost.bodyYaw = bodyYaw;
        ghost.prevHeadYaw = ghost.headYaw = headYaw;
        if (ghost instanceof GhostEntity spirit) spirit.setVisible(true);
        if (ghost instanceof PlayerGhostEntity playerGhost && appearance.contains("SkinOwner")) {
            playerGhost.setPlayerUuid(appearance.getString("SkinOwner"));
        }
        return capture(ghost, bodyYaw, appearance.getInt("MissingParts"), appearance);
    }

    static List<List<GhostSliceMesh.Face>> captureGeometry(LivingEntity ghost, float yaw, int mask) {
        var renderer = MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(ghost);
        GhostLimbModel limbs = ghost instanceof GeoAnimatable animatable && renderer instanceof GeoEntityRenderer<?> geo
                ? GhostLimbModel.forResource(GhostLimbModel.resource(geo.getGeoModel(), animatable)) : null;
        var collector = new GhostSliceCapture(true, limbs);
        captureSession = new CaptureSession(ghost, mask, collector);
        try {
            renderer.render(ghost, yaw, 1, new MatrixStack(), layer -> layer.getDrawMode() == VertexFormat.DrawMode.QUADS
                    && layer.getVertexFormat().equals(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL)
                    ? collector : DISCARD, 15728880);
        } finally {
            captureSession = null;
        }
        return collector.geometry();
    }

    private static Snapshot capture(LivingEntity ghost, float yaw, int mask, NbtCompound appearance) {
        var geometry = captureGeometry(ghost, yaw, mask);
        if (geometry.isEmpty()) return null;
        boolean explicit = GhostCut.isExplicit(appearance);
        boolean anatomical = !explicit && appearance.getBoolean("Anatomical");
        GhostCut cut = GhostCut.fromAppearance(appearance);
        long seed = appearance.getLong("Seed");
        for (int attempt = 0; attempt < (explicit || anatomical ? 1 : 4); attempt++) {
            Vec3d normal = attempt == 0 ? cut.normal() : GhostCut.fromSeed(seed + 15731L * attempt).normal();
            GhostSliceMesh.Split split = GhostSliceMesh.split(geometry, normal, cut.firstUnits() / (double) GhostCut.WHOLE);
            if (split != null) {
                var renderer = MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(ghost);
                return new Snapshot(renderer.getTexture(ghost), split,
                        GhostFragmentPose.create(split, false, yaw, anatomical, explicit),
                        GhostFragmentPose.create(split, true, yaw, anatomical, explicit));
            }
        }
        return null;
    }

    private static void drawFaces(List<GhostSliceMesh.Face> faces, GhostFragmentPose.Frame frame, MatrixStack matrices,
                                  VertexConsumer buffer, int light) {
        for (Leg leg : GhostFragmentPose.groups()) {
            matrices.push();
            frame.applySwing(matrices, leg);
            for (GhostSliceMesh.Face face : faces) {
                if (face.leg() == leg) drawFace(face, matrices.peek(), buffer, light);
            }
            matrices.pop();
        }
    }

    private static void drawFace(GhostSliceMesh.Face face, MatrixStack.Entry matrices, VertexConsumer buffer, int light) {
        var vertices = face.vertices();
        if (vertices.size() == 4) {
            for (var vertex : vertices) emit(vertex, face, matrices, buffer, light);
            return;
        }
        for (int index = 1; index + 1 < vertices.size(); index++) {
            emit(vertices.get(0), face, matrices, buffer, light);
            emit(vertices.get(index), face, matrices, buffer, light);
            emit(vertices.get(index + 1), face, matrices, buffer, light);
            emit(vertices.get(index + 1), face, matrices, buffer, light);
        }
    }

    private static void emit(GhostSliceMesh.Vertex vertex, GhostSliceMesh.Face face, MatrixStack.Entry matrices,
                             VertexConsumer buffer, int light) {
        Vec3d point = vertex.position();
        Vec3d normal = face.normal();
        buffer.vertex(matrices.getPositionMatrix(), (float) point.x, (float) point.y, (float) point.z)
                .color(face.tint()).texture(vertex.u(), vertex.v()).overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(matrices.getNormalMatrix(), (float) normal.x, (float) normal.y, (float) normal.z).next();
    }

    private static void registerSectionTexture() {
        int size = 32;
        NativeImageBackedTexture texture = new NativeImageBackedTexture(size, size, false);
        var image = texture.getImage();
        Random noise = new Random(95818);
        for (int row = 0; row < size; row++) {
            for (int column = 0; column < size; column++) {
                double angle = column * Math.PI / 16;
                double band = Math.sin(row * Math.PI / 4 + 1.8 * Math.sin(angle + row * Math.PI / 16));
                int grain = noise.nextInt(24);
                int vein = band > 0.86 ? 50 : band < -0.72 ? -14 : 0;
                int red = 105 + grain + vein;
                int green = 30 + grain / 2 + vein / 2;
                int blue = 52 + grain / 2 + vein / 2;
                image.setColor(column, row, 0xFF000000 | blue << 16 | green << 8 | red);
            }
        }
        texture.upload();
        MinecraftClient.getInstance().getTextureManager().registerTexture(SECTION_TEXTURE, texture);
        textureReady = true;
    }

    private record CaptureSession(LivingEntity ghost, int mask, GhostSliceCapture collector) { }

    private record Snapshot(Identifier texture, GhostSliceMesh.Split split, GhostFragmentPose negative, GhostFragmentPose positive) { }
}
