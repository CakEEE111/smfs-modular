package com.example.smfsaddon.client;

import com.example.smfsaddon.dismember.GhostCut;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityType;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class SpearCutPreview {
    static final int FIRST = 0xEF9F68;
    static final int SECOND = 0x77DED4;
    private static final Vec3d CENTER = new Vec3d(0, 0.98, 0);
    private static final Vec3d LIGHT = new Vec3d(-0.24, 0.7, 0.65).normalize();
    private List<List<GhostSliceMesh.Face>> geometry;
    private GhostCut lastCut;
    private final List<Polygon> polygons = new ArrayList<>();

    boolean render(DrawContext context, ClientWorld world, GhostCut cut, int centerX, int centerY, int height) {
        if (geometry == null && world != null) {
            var model = EntityType.ZOMBIE.create(world);
            if (model == null) return false;
            geometry = GhostFragmentRenderer.captureGeometry(model, 0, 0);
        }
        if (geometry == null || geometry.isEmpty() || height < 1) return false;
        if (!cut.equals(lastCut)) rebuild(cut);
        if (polygons.isEmpty()) return false;

        context.draw();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        try {
            var buffer = Tessellator.getInstance().getBuffer();
            var matrix = context.getMatrices().peek().getPositionMatrix();
            float scale = height * 0.36f;
            buffer.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
            for (Polygon polygon : polygons) {
                var points = polygon.points();
                for (int index = 1; index + 1 < points.size(); index++) {
                    polygon.emit(buffer, matrix, points.get(0), centerX, centerY, scale);
                    polygon.emit(buffer, matrix, points.get(index), centerX, centerY, scale);
                    polygon.emit(buffer, matrix, points.get(index + 1), centerX, centerY, scale);
                }
            }
            BufferRenderer.drawWithGlobalProgram(buffer.end());
        } finally {
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
        }
        return true;
    }

    private void rebuild(GhostCut cut) {
        lastCut = cut;
        polygons.clear();
        var split = GhostSliceMesh.split(geometry, cut.normal(), cut.firstUnits() / (double) GhostCut.WHOLE);
        if (split == null) return;
        Vec3d gap = cut.normal().multiply(0.13);
        addFaces(split.negative().skin(), gap.negate(), FIRST, false);
        addFaces(split.negative().section(), gap.negate(), FIRST, true);
        addFaces(split.positive().skin(), gap, SECOND, false);
        addFaces(split.positive().section(), gap, SECOND, true);
        polygons.sort(Comparator.comparingDouble(Polygon::depth));
    }

    private void addFaces(List<GhostSliceMesh.Face> faces, Vec3d gap, int color, boolean section) {
        for (var face : faces) {
            Vec3d normal = view(face.normal());
            if (normal.z <= 0.001) continue;
            var points = face.vertices().stream().map(vertex -> view(vertex.position().add(gap).subtract(CENTER))).toList();
            double depth = points.stream().mapToDouble(point -> point.z).average().orElse(0);
            double shade = section ? 1.0 : 0.53 + 0.40 * Math.max(0, normal.dotProduct(LIGHT));
            polygons.add(new Polygon(points, depth, (int) ((color >> 16) * shade), (int) ((color >> 8 & 255) * shade),
                    (int) ((color & 255) * shade)));
        }
    }

    private static Vec3d view(Vec3d point) {
        return point.rotateY(0.48f).rotateX(0.15f);
    }

    private record Polygon(List<Vec3d> points, double depth, int red, int green, int blue) {
        void emit(BufferBuilder buffer, Matrix4f matrix, Vec3d point,
                  int centerX, int centerY, float scale) {
            buffer.vertex(matrix, centerX + (float) point.x * scale, centerY - (float) point.y * scale, 0)
                    .color(red, green, blue, 255).next();
        }
    }
}
