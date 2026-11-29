package com.example.smfsaddon.client;

import com.example.smfsaddon.client.GhostLimbModel.Leg;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class GhostSliceCapture implements VertexConsumer {
    private final boolean enabled;
    private final List<List<GhostSliceMesh.Face>> geometry = new ArrayList<>();
    private final List<GhostSliceMesh.Face> faces = new ArrayList<>();
    private final List<GhostSliceMesh.Vertex> vertices = new ArrayList<>(4);
    private final Map<ModelPart, Leg> bipedParts = new IdentityHashMap<>();
    private final GhostLimbModel limbModel;
    private Leg leg = Leg.NONE;
    private Vec3d position;
    private Vec3d normal;
    private int tint;
    private float u;
    private float v;

    GhostSliceCapture(boolean enabled, GhostLimbModel limbModel) {
        this.enabled = enabled;
        this.limbModel = limbModel;
    }

    List<List<GhostSliceMesh.Face>> geometry() {
        return geometry;
    }

    public void beginCubes() {
        faces.clear();
        vertices.clear();
    }

    public void endCuboid() {
        addCube(faces, leg);
        beginCubes();
    }

    void labelBipedLegs(ModelPart left, ModelPart right) {
        bipedParts.put(left, Leg.LEFT);
        bipedParts.put(right, Leg.RIGHT);
    }

    public void selectBipedPart(ModelPart part) {
        leg = bipedParts.getOrDefault(part, Leg.NONE);
    }

    public void endGeoBone(GeoBone bone) {
        if (!faces.isEmpty()) {
            Leg boneLeg = Leg.NONE;
            for (GeoBone current = bone; limbModel != null && current != null && boneLeg == Leg.NONE; current = current.getParent()) {
                boneLeg = limbModel.leg(current.getName());
            }
            int start = 0;
            for (GeoCube cube : bone.getCubes()) {
                int count = (int) java.util.Arrays.stream(cube.quads()).filter(Objects::nonNull).count();
                int end = start + count;
                if (end > faces.size()) {
                    break;
                }
                addCube(faces.subList(start, end), boneLeg);
                start = end;
            }
        }
        beginCubes();
    }

    private void addCube(List<GhostSliceMesh.Face> cube, Leg leg) {
        if (!cube.isEmpty()) {
            geometry.add(cube.stream().map(face -> new GhostSliceMesh.Face(face.vertices(), face.normal(), face.tint(), leg)).toList());
        }
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        if (enabled) position = new Vec3d(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha) {
        tint = alpha << 24 | red << 16 | green << 8 | blue;
        return this;
    }

    @Override
    public VertexConsumer texture(float u, float v) {
        this.u = u;
        this.v = v;
        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer light(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        if (enabled) normal = new Vec3d(x, y, z).normalize();
        return this;
    }

    @Override
    public void next() {
        if (enabled) {
            vertices.add(new GhostSliceMesh.Vertex(position, u, v));
            if (vertices.size() == 4) {
                faces.add(new GhostSliceMesh.Face(List.copyOf(vertices), normal, tint, Leg.NONE));
                vertices.clear();
            }
        }
    }

    @Override public void fixedColor(int red, int green, int blue, int alpha) { }

    @Override public void unfixColor() { }
}
