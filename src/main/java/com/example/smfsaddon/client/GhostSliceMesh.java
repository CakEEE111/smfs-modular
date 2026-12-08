package com.example.smfsaddon.client;

import com.example.smfsaddon.client.GhostLimbModel.Leg;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class GhostSliceMesh {
    private static final double EPSILON = 1.0e-7;
    private static final double MERGE_DISTANCE_SQUARED = 1.0e-12;

    record Vertex(Vec3d position, float u, float v) {
        Vertex interpolate(Vertex other, double fraction) {
            return new Vertex(position.lerp(other.position, fraction),
                    (float) (u + (other.u - u) * fraction), (float) (v + (other.v - v) * fraction));
        }
    }

    record Face(List<Vertex> vertices, Vec3d normal, int tint, Leg leg) { }

    record Piece(List<Face> skin, List<Face> section, Vec3d pivot) {
        boolean hasLeg(Leg leg) {
            return skin.stream().anyMatch(face -> face.leg() == leg);
        }

        boolean retainsFoot(Leg leg, Piece other) {
            double low = lowestLegPoint(leg);
            return Double.isFinite(low) && low <= other.lowestLegPoint(leg) + 1.0e-4;
        }

        private double lowestLegPoint(Leg leg) {
            double low = Double.POSITIVE_INFINITY;
            for (Face face : skin) {
                if (face.leg() != leg) continue;
                for (Vertex vertex : face.vertices()) low = Math.min(low, vertex.position().y);
            }
            return low;
        }
    }

    record Split(Piece negative, Piece positive, Vec3d normal, double negativeFraction, Vec3d leftHip, Vec3d rightHip) { }

    private record Cube(List<Face> faces, Vec3d center, double min, double max, double volume) { }

    private GhostSliceMesh() { }

    static Split split(List<List<Face>> geometry, Vec3d normal, double fraction) {
        Vec3d tangent = normal.crossProduct(Math.abs(normal.y) < 0.9 ? new Vec3d(0, 1, 0) : new Vec3d(1, 0, 0)).normalize();
        Vec3d bitangent = normal.crossProduct(tangent);
        List<Cube> cubes = new ArrayList<>(geometry.size());
        double total = 0;
        double lower = Double.POSITIVE_INFINITY;
        double upper = Double.NEGATIVE_INFINITY;
        for (List<Face> faces : geometry) {
            Cube cube = measure(faces, normal);
            cubes.add(cube);
            if (cube.volume > EPSILON) {
                lower = Math.min(lower, cube.min);
                upper = Math.max(upper, cube.max);
                total += cube.volume;
            }
        }
        if (total <= EPSILON) {
            return null;
        }
        for (int step = 0; step < 20; step++) {
            double offset = (lower + upper) * 0.5;
            double volume = 0;
            for (Cube cube : cubes) {
                volume += negativeVolume(cube, normal, tangent, bitangent, offset);
            }
            if (volume < total * fraction) {
                lower = offset;
            } else {
                upper = offset;
            }
        }

        double offset = (lower + upper) * 0.5;
        List<Face> negativeSkin = new ArrayList<>();
        List<Face> positiveSkin = new ArrayList<>();
        List<Face> negativeSection = new ArrayList<>();
        List<Face> positiveSection = new ArrayList<>();
        double negativeVolume = 0;
        for (Cube cube : cubes) {
            negativeVolume += negativeVolume(cube, normal, tangent, bitangent, offset);
            List<Vec3d> rim = new ArrayList<>(6);
            for (Face face : cube.faces) {
                addFace(negativeSkin, clip(face, normal, offset, null), face);
                addFace(positiveSkin, clip(face, normal.negate(), -offset, cube.volume > EPSILON ? rim : null), face);
            }
            if (cube.min < offset - EPSILON && cube.max > offset + EPSILON && rim.size() >= 3) {
                sortRim(rim, tangent, bitangent);
                Leg leg = cube.faces.get(0).leg;
                negativeSection.add(section(rim, normal, tangent, bitangent, leg));
                java.util.Collections.reverse(rim);
                positiveSection.add(section(rim, normal.negate(), tangent, bitangent, leg));
            }
        }
        if (negativeSkin.isEmpty() || positiveSkin.isEmpty()) {
            return null;
        }
        return new Split(piece(negativeSkin, negativeSection), piece(positiveSkin, positiveSection), normal, negativeVolume / total,
                legPivot(geometry, Leg.LEFT), legPivot(geometry, Leg.RIGHT));
    }

    private static Vec3d legPivot(List<List<Face>> geometry, Leg leg) {
        List<Face> faces = geometry.stream().flatMap(List::stream).filter(face -> face.leg == leg).toList();
        if (faces.isEmpty()) return null;
        Vec3d[] bounds = bounds(faces);
        Vec3d center = bounds[0].lerp(bounds[1], 0.5);
        return new Vec3d(center.x, bounds[1].y, center.z);
    }

    private static Cube measure(List<Face> faces, Vec3d normal) {
        Vec3d center = Vec3d.ZERO;
        int count = 0;
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (Face face : faces) {
            for (Vertex vertex : face.vertices) {
                center = center.add(vertex.position);
                count++;
                double projection = normal.dotProduct(vertex.position);
                min = Math.min(min, projection);
                max = Math.max(max, projection);
            }
        }
        center = center.multiply(1.0 / count);
        double volume = 0;
        if (faces.size() == 6) {
            for (Face face : faces) {
                volume += faceVolume(face.vertices.stream().map(Vertex::position).toList(), center);
            }
        }
        return new Cube(faces, center, min, max, volume);
    }

    private static double negativeVolume(Cube cube, Vec3d normal, Vec3d tangent, Vec3d bitangent, double offset) {
        if (cube.volume <= EPSILON || cube.min >= offset) {
            return 0;
        }
        if (cube.max <= offset) {
            return cube.volume;
        }
        List<Vec3d> rim = new ArrayList<>(6);
        List<List<Vec3d>> polygons = new ArrayList<>(6);
        Vec3d inside = Vec3d.ZERO;
        int count = 0;
        for (Face face : cube.faces) {
            List<Vec3d> polygon = clip(face, normal, offset, rim).stream().map(Vertex::position).toList();
            if (polygon.size() >= 3) {
                polygons.add(polygon);
                for (Vec3d point : polygon) {
                    inside = inside.add(point);
                    count++;
                }
            }
        }
        if (count == 0 || rim.size() < 3) {
            return 0;
        }
        inside = inside.multiply(1.0 / count);
        sortRim(rim, tangent, bitangent);
        double volume = faceVolume(rim, inside);
        for (List<Vec3d> polygon : polygons) {
            volume += faceVolume(polygon, inside);
        }
        return volume;
    }

    private static double faceVolume(List<Vec3d> polygon, Vec3d inside) {
        Vec3d first = polygon.get(0).subtract(inside);
        double result = 0;
        for (int index = 1; index + 1 < polygon.size(); index++) {
            result += Math.abs(first.dotProduct(polygon.get(index).subtract(inside)
                    .crossProduct(polygon.get(index + 1).subtract(inside))));
        }
        return result / 6;
    }

    private static List<Vertex> clip(Face face, Vec3d normal, double offset, List<Vec3d> rim) {
        List<Vertex> result = new ArrayList<>(6);
        Vertex previous = face.vertices.get(face.vertices.size() - 1);
        double previousDistance = normal.dotProduct(previous.position) - offset;
        for (Vertex current : face.vertices) {
            double distance = normal.dotProduct(current.position) - offset;
            if ((previousDistance < -EPSILON && distance > EPSILON) || (previousDistance > EPSILON && distance < -EPSILON)) {
                Vertex crossing = previous.interpolate(current, previousDistance / (previousDistance - distance));
                result.add(crossing);
                addRimPoint(rim, crossing.position);
            }
            if (distance <= EPSILON) {
                result.add(current);
                if (distance >= -EPSILON) {
                    addRimPoint(rim, current.position);
                }
            }
            previous = current;
            previousDistance = distance;
        }
        return result;
    }

    private static void addRimPoint(List<Vec3d> rim, Vec3d point) {
        if (rim != null && rim.stream().noneMatch(other -> other.squaredDistanceTo(point) < MERGE_DISTANCE_SQUARED)) {
            rim.add(point);
        }
    }

    private static void addFace(List<Face> target, List<Vertex> vertices, Face source) {
        if (vertices.size() >= 3) {
            target.add(new Face(vertices, source.normal, source.tint, source.leg));
        }
    }

    private static void sortRim(List<Vec3d> rim, Vec3d tangent, Vec3d bitangent) {
        Vec3d sum = Vec3d.ZERO;
        for (Vec3d point : rim) {
            sum = sum.add(point);
        }
        Vec3d center = sum.multiply(1.0 / rim.size());
        rim.sort(Comparator.comparingDouble(point -> Math.atan2(point.subtract(center).dotProduct(bitangent),
                point.subtract(center).dotProduct(tangent))));
    }

    private static Face section(List<Vec3d> rim, Vec3d normal, Vec3d tangent, Vec3d bitangent, Leg leg) {
        return new Face(rim.stream().map(point -> new Vertex(point, (float) point.dotProduct(tangent),
                (float) point.dotProduct(bitangent))).toList(), normal, 0xFFFFFFFF, leg);
    }

    private static Piece piece(List<Face> skin, List<Face> section) {
        Vec3d[] bounds = bounds(skin);
        return new Piece(skin, section, bounds[0].lerp(bounds[1], 0.5));
    }

    private static Vec3d[] bounds(List<Face> faces) {
        Vec3d min = new Vec3d(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
        Vec3d max = new Vec3d(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY);
        for (Face face : faces) {
            for (Vertex vertex : face.vertices) {
                Vec3d point = vertex.position;
                min = new Vec3d(Math.min(min.x, point.x), Math.min(min.y, point.y), Math.min(min.z, point.z));
                max = new Vec3d(Math.max(max.x, point.x), Math.max(max.y, point.y), Math.max(max.z, point.z));
            }
        }
        return new Vec3d[]{min, max};
    }
}
