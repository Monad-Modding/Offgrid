package dev.tazer.offgrid.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class Faces {

    public static Direction.Axis first(Direction.Axis axis) {
        return axis == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X;
    }

    public static Direction.Axis second(Direction.Axis axis) {
        return axis == Direction.Axis.Z ? Direction.Axis.Y : Direction.Axis.Z;
    }

    public static VoxelShape flat(AABB box, Direction.Axis first, Direction.Axis second) {
        return Shapes.box(box.min(first), 0, box.min(second), box.max(first), 1, box.max(second));
    }

    public static Vec3 compose(Direction.Axis axis, double depth, Direction.Axis first, double firstValue, Direction.Axis second, double secondValue) {
        double[] values = new double[3];
        values[axis.ordinal()] = depth;
        values[first.ordinal()] = firstValue;
        values[second.ordinal()] = secondValue;

        return new Vec3(values[0], values[1], values[2]);
    }

    public static Vec3 along(Direction.Axis axis, double value) {
        return compose(axis, value, first(axis), 0, second(axis), 0);
    }

    public static double depth(AABB box, Direction face) {
        Direction.Axis axis = face.getAxis();
        int step = face.getAxisDirection().getStep();
        return step > 0 ? box.max(axis) - 1 : box.min(axis);
    }

    public static double plane(BlockPos clicked, AABB box, Direction face) {
        Direction.Axis axis = face.getAxis();
        return axis.choose(clicked.getX(), clicked.getY(), clicked.getZ()) + (face.getAxisDirection().getStep() > 0 ? box.max(axis) : box.min(axis));
    }

    public static Vec3 onPlane(double x, double y, double z, Direction.Axis axis, double plane) {
        return switch (axis) {
            case X -> new Vec3(plane, y, z);
            case Y -> new Vec3(x, plane, z);
            case Z -> new Vec3(x, y, plane);
        };
    }

    @Nullable
    public static AABB boxAt(VoxelShape shape, Direction face, Vec3 hit) {
        List<AABB> boxes = shape.toAabbs();
        if (boxes.isEmpty()) return null;
        Direction.Axis axis = face.getAxis();
        int step = face.getAxisDirection().getStep();
        double surface = Double.NaN;

        for (AABB box : boxes) {
            if (!within(box, axis, hit)) {
                continue;
            }

            double value = step > 0 ? box.max(axis) : box.min(axis);
            if (Math.abs(value - axis.choose(hit.x, hit.y, hit.z)) <= Support.EPSILON) {
                surface = value;
                break;
            }

            if (Double.isNaN(surface) || (step > 0 ? value > surface : value < surface)) {
                surface = value;
            }
        }

        if (Double.isNaN(surface)) return null;
        List<AABB> level = new ArrayList<>();
        AABB merged = null;

        for (AABB box : boxes) {
            double value = step > 0 ? box.max(axis) : box.min(axis);
            if (Math.abs(value - surface) > Support.EPSILON) {
                continue;
            }

            if (merged == null && within(box, axis, hit)) {
                merged = box;
            } else {
                level.add(box);
            }
        }

        boolean grew = merged != null;
        while (grew) {
            grew = false;

            for (int i = 0; i < level.size(); i++) {
                AABB box = level.get(i);
                if (touches(merged, box, axis)) {
                    merged = merged.minmax(box);
                    level.remove(i);
                    grew = true;
                    break;
                }
            }
        }

        return merged;
    }

    public static AABB clipObstructed(VoxelShape shape, AABB box, Direction face) {
        Direction.Axis axis = face.getAxis();
        int step = face.getAxisDirection().getStep();
        double surface = step > 0 ? box.max(axis) : box.min(axis);
        AABB clipped = box;

        for (AABB other : shape.toAabbs()) {
            boolean beyond = step > 0 ? other.min(axis) >= surface - Support.EPSILON : other.max(axis) <= surface + Support.EPSILON;
            double ownSurface = step > 0 ? other.max(axis) : other.min(axis);
            if (!beyond || Math.abs(ownSurface - surface) <= Support.EPSILON) {
                continue;
            }

            for (Direction.Axis lateral : Direction.Axis.values()) {
                if (lateral == axis) {
                    continue;
                }

                Direction.Axis across = remaining(axis, lateral);
                if (other.min(across) > clipped.min(across) + Support.EPSILON || other.max(across) < clipped.max(across) - Support.EPSILON) {
                    continue;
                }

                clipped = clipInterval(clipped, lateral, other.min(lateral), other.max(lateral));
            }
        }

        return clipped;
    }

    private static AABB clipInterval(AABB box, Direction.Axis axis, double from, double to) {
        double lower = Math.max(0, from - box.min(axis));
        double upper = Math.max(0, box.max(axis) - to);
        if (lower <= Support.EPSILON && upper <= Support.EPSILON) return box;
        double min = lower >= upper ? box.min(axis) : to;
        double max = lower >= upper ? from : box.max(axis);
        return switch (axis) {
            case X -> new AABB(min, box.minY, box.minZ, max, box.maxY, box.maxZ);
            case Y -> new AABB(box.minX, min, box.minZ, box.maxX, max, box.maxZ);
            case Z -> new AABB(box.minX, box.minY, min, box.maxX, box.maxY, max);
        };
    }

    private static Direction.Axis remaining(Direction.Axis first, Direction.Axis second) {
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (axis != first && axis != second) return axis;
        }

        return second;
    }

    private static boolean touches(AABB first, AABB second, Direction.Axis axis) {
        for (Direction.Axis other : Direction.Axis.values()) {
            if (other == axis) {
                continue;
            }

            if (first.max(other) < second.min(other) - Support.EPSILON) return false;
            if (second.max(other) < first.min(other) - Support.EPSILON) return false;
        }

        return true;
    }

    public static boolean within(AABB box, Direction.Axis axis, Vec3 hit) {
        for (Direction.Axis other : Direction.Axis.values()) {
            if (other == axis) {
                continue;
            }

            double value = other.choose(hit.x, hit.y, hit.z);
            if (value < box.min(other) - Support.EPSILON || value > box.max(other) + Support.EPSILON) return false;
        }

        return true;
    }

    public static double snap(double value) {
        return Math.signum(value) * Math.floor(Math.abs(value) * 16 + 0.5) / 16;
    }
}
