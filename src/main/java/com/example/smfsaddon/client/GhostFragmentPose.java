package com.example.smfsaddon.client;

import com.example.smfsaddon.client.GhostLimbModel.Leg;
import com.example.smfsaddon.dismember.GhostCut;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

record GhostFragmentPose(GhostSliceMesh.Piece piece, Vec3d leftAxis, Quaternionf standingTilt,
                         Vec3d leftHip, Vec3d rightHip) {
    private static final Leg[] GROUPS = Leg.values();

    static GhostFragmentPose create(GhostSliceMesh.Split split, boolean positive, float sourceYaw, boolean anatomical,
                                    boolean explicit) {
        GhostSliceMesh.Piece piece = positive ? split.positive() : split.negative();
        GhostSliceMesh.Piece other = positive ? split.negative() : split.positive();
        Vec3d outward = positive ? split.normal().negate() : split.normal();
        Vec3d leftAxis = GhostCut.leftAxis(sourceYaw);
        boolean stepLeft = piece.hasLeg(Leg.LEFT);
        boolean stepRight = piece.hasLeg(Leg.RIGHT);
        if (explicit) {
            stepLeft = piece.retainsFoot(Leg.LEFT, other);
            stepRight = piece.retainsFoot(Leg.RIGHT, other);
        } else if (anatomical) {
            if (Math.abs(outward.y) > 0.99) {
                if (outward.y < 0) stepLeft = stepRight = false;
            } else {
                double side = outward.dotProduct(leftAxis);
                stepLeft &= side < 0;
                stepRight &= side > 0;
            }
        }
        Quaternionf tilt = new Quaternionf();
        if (!stepLeft && !stepRight && outward.y > -0.999999) {
            tilt.rotationTo(outward.toVector3f(), new Vector3f(0, -1, 0));
        }
        return new GhostFragmentPose(piece, leftAxis, tilt, stepLeft ? split.leftHip() : null, stepRight ? split.rightHip() : null);
    }

    static Leg[] groups() {
        return GROUPS;
    }

    Frame frame(Quaternionf rotation, float phase, float strength) {
        float stride = MathHelper.sin(phase) * MathHelper.clamp(strength * 4.5f, 0, 1) * 0.72f;
        Vector3f up = new Quaternionf(rotation).conjugate().transform(new Vector3f(0, 1, 0));
        LegSwing left = swing(leftHip, stride, up);
        LegSwing right = swing(rightHip, -stride, up);
        double floor = Double.POSITIVE_INFINITY;
        Vec3d pivot = piece.pivot();
        for (GhostSliceMesh.Face face : piece.skin()) {
            LegSwing swing = switch (face.leg()) {
                case LEFT -> left;
                case RIGHT -> right;
                default -> null;
            };
            Vector3f direction = swing == null ? up : swing.up();
            Vec3d anchor = swing == null ? pivot : swing.hip();
            double bias = swing == null ? 0 : project(anchor, pivot, up);
            for (GhostSliceMesh.Vertex vertex : face.vertices()) {
                floor = Math.min(floor, project(vertex.position(), anchor, direction) + bias);
            }
        }
        return new Frame(floor, left, right);
    }

    private LegSwing swing(Vec3d hip, float angle, Vector3f up) {
        if (hip == null || angle == 0) return null;
        Quaternionf rotation = RotationAxis.of(leftAxis.toVector3f()).rotation(angle);
        return new LegSwing(hip, rotation, new Quaternionf(rotation).conjugate().transform(new Vector3f(up)));
    }

    private static double project(Vec3d point, Vec3d origin, Vector3f up) {
        return (point.x - origin.x) * up.x + (point.y - origin.y) * up.y + (point.z - origin.z) * up.z;
    }

    record Frame(double floor, LegSwing left, LegSwing right) {
        void applySwing(MatrixStack matrices, Leg leg) {
            LegSwing swing = switch (leg) {
                case LEFT -> left;
                case RIGHT -> right;
                default -> null;
            };
            if (swing != null) {
                Vec3d hip = swing.hip();
                matrices.translate(hip.x, hip.y, hip.z);
                matrices.multiply(swing.rotation());
                matrices.translate(-hip.x, -hip.y, -hip.z);
            }
        }
    }

    record LegSwing(Vec3d hip, Quaternionf rotation, Vector3f up) { }
}
