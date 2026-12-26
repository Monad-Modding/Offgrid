package dev.tazer.offgrid.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public class MountSpots {

    public static Vec3 mountOffsetFor(Level level, BlockPos clicked, Direction face, Vec3 location, Vec3 centre) {
        Vec3 hit = location.subtract(clicked.getX(), clicked.getY(), clicked.getZ());
        VoxelShape shape = Surfaces.surfaceAt(level, clicked, null).outline();
        AABB box = Faces.boxAt(shape, face, hit);
        if (box == null) return Vec3.ZERO;
        box = Faces.clipObstructed(shape, box, face);
        Direction.Axis axis = face.getAxis();
        double depth = Faces.depth(box, face);
        if (depth == 0) return Vec3.ZERO;
        double plane = Faces.plane(clicked, box, face);
        Direction.Axis first = Faces.first(axis);
        Direction.Axis second = Faces.second(axis);
        Vec3 grid = Faces.compose(axis, depth, first, 0, second, 0);
        Vec3 centred = Faces.compose(axis, depth, first, Faces.snap(first.choose(clicked.getX(), clicked.getY(), clicked.getZ()) + (box.min(first) + box.max(first)) * 0.5 - first.choose(centre.x, centre.y, centre.z)), second, Faces.snap(second.choose(clicked.getX(), clicked.getY(), clicked.getZ()) + (box.min(second) + box.max(second)) * 0.5 - second.choose(centre.x, centre.y, centre.z)));
        for (Vec3 candidate : List.of(grid, centred)) {
            Vec3 point = Faces.onPlane(centre.x + candidate.x, centre.y + candidate.y, centre.z + candidate.z, axis, plane);
            if (Surfaces.supports(level, point, face)) return candidate;
        }

        return Vec3.ZERO;
    }

    public static Hanging hangingOffsetsFor(Level level, BlockPos clicked, Direction face, Vec3 location, AABB hanging, boolean onGrid) {
        Vec3 hit = location.subtract(clicked.getX(), clicked.getY(), clicked.getZ());
        VoxelShape outline = Surfaces.surfaceAt(level, clicked, null).outline();
        AABB box = Faces.boxAt(outline, face, hit);
        if (box == null) return new Hanging(List.of(), List.of(), true);
        box = Faces.clipObstructed(outline, box, face);
        Direction.Axis axis = face.getAxis();
        double edge = axis.choose(clicked.getX(), clicked.getY(), clicked.getZ()) + (face.getAxisDirection().getStep() > 0 ? 1 : 0);
        boolean flush = Math.abs(Faces.plane(clicked, box, face) - edge) <= Support.EPSILON;
        List<Vec3> covered = coveredOffsets(level, clicked, face, box, hanging);
        List<Vec3> offsets = new ArrayList<>();
        addHangingOffsets(offsets, clicked, face, box, hanging, onGrid);
        AABB front = frontBox(outline, face, hit, box);
        if (front != null) {
            covered.addAll(coveredOffsets(level, clicked, face, front, hanging));
            addHangingOffsets(offsets, clicked, face, front, hanging, onGrid);
        }

        return new Hanging(covered, offsets, flush);
    }

    public static List<Occupant> holders(Level level, Direction face, AABB box) {
        List<Occupant> holders = new ArrayList<>();
        Direction back = face.getOpposite();
        AABB behind = box.move(back.getStepX() * 0.0625, back.getStepY() * 0.0625, back.getStepZ() * 0.0625).deflate(Support.EPSILON);

        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(behind.minX, behind.minY, behind.minZ), BlockPos.containing(behind.maxX, behind.maxY, behind.maxZ))) {
            if (!level.hasChunkAt(pos)) {
                continue;
            }

            for (Occupant occupant : Occupant.in(level, pos.immutable())) {
                if (isFirm(level, occupant) && !holders.contains(occupant) && isAgainst(level, occupant, face, box)) {
                    holders.add(occupant);
                }
            }
        }

        return holders;
    }

    public static boolean backs(Level level, Direction face, AABB box) {
        Direction into = face.getOpposite();
        AABB behind = box.deflate(Support.EPSILON).expandTowards(into.getStepX(), into.getStepY(), into.getStepZ());
        AABB back = box.move(into.getStepX() * 0.0625, into.getStepY() * 0.0625, into.getStepZ() * 0.0625).deflate(Support.EPSILON);

        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(back.minX, back.minY, back.minZ), BlockPos.containing(back.maxX, back.maxY, back.maxZ))) {
            if (level.hasChunkAt(pos) && !holdsAnything(level, pos.immutable(), behind) && !holdsAnything(level, pos.relative(into), behind)) return false;
        }

        return true;
    }

    private static List<Vec3> coveredOffsets(Level level, BlockPos clicked, Direction face, AABB box, AABB hanging) {
        Direction.Axis axis = face.getAxis();
        Direction.Axis first = Faces.first(axis);
        Direction.Axis second = Faces.second(axis);
        double plane = Faces.plane(clicked, box, face);
        double along = Faces.snap(plane - (face.getAxisDirection().getStep() > 0 ? hanging.min(axis) : hanging.max(axis)));
        AABB touched = box.move(clicked);
        double width = Math.ceil(hanging.max(first) - hanging.min(first) - Support.EPSILON);
        double height = Math.ceil(hanging.max(second) - hanging.min(second) - Support.EPSILON);
        List<AABB> faces = facesOn(level, face, plane, touched.inflate(Math.max(width, height)));
        List<Vec3> covered = new ArrayList<>();

        if (isCovered(faces, hanging, first, second)) {
            covered.add(Faces.compose(axis, along, first, 0, second, 0));
            return covered;
        }

        double firstMiddle = (hanging.min(first) + hanging.max(first)) * 0.5;
        double secondMiddle = (hanging.min(second) + hanging.max(second)) * 0.5;
        Vec3 corner = Faces.compose(axis, 0, first, firstMiddle - width * 0.5, second, secondMiddle - height * 0.5);
        AABB space = new AABB(corner, corner.add(Faces.compose(axis, 1, first, width, second, height)));

        for (double firstShift : edgeShifts(faces, space, touched, first)) {
            for (double secondShift : edgeShifts(faces, space, touched, second)) {
                Vec3 shift = Faces.compose(axis, 0, first, firstShift, second, secondShift);
                if (isCovered(faces, space.move(shift), first, second)) {
                    covered.add(shift.add(Faces.along(axis, along)));
                }
            }
        }

        covered.sort(Comparator.comparingDouble(Vec3::lengthSqr));

        return covered;
    }

    private static List<AABB> facesOn(Level level, Direction face, double plane, AABB area) {
        Direction.Axis axis = face.getAxis();
        boolean positive = face.getAxisDirection().getStep() > 0;
        OffgridLevel offgrid = OffgridLevel.of(level);
        List<AABB> faces = new ArrayList<>();

        for (BlockPos cursor : BlockPos.betweenClosed(BlockPos.containing(area.minX, area.minY, area.minZ).offset(-1, -1, -1), BlockPos.containing(area.maxX, area.maxY, area.maxZ).offset(1, 1, 1))) {
            if (Math.abs(axis.choose(cursor.getX(), cursor.getY(), cursor.getZ()) + 0.5 - plane) > 2 || !level.hasChunkAt(cursor)) {
                continue;
            }

            BlockPos pos = cursor.immutable();
            Vec3 offset = Offsets.at(level, pos);
            List<Occupant> occupants = new ArrayList<>();
            occupants.add(Occupant.real(pos, offgrid.getRealState(pos), offset == null ? Vec3.ZERO : offset));

            for (Overlay overlay : offgrid.getOverlays(pos)) {
                occupants.add(Occupant.of(pos, overlay));
            }

            for (Occupant occupant : occupants) {
                if (!isFirm(level, occupant)) {
                    continue;
                }

                for (AABB part : occupant.outline(level).toAabbs()) {
                    AABB moved = part.move(pos);
                    if (Math.abs((positive ? moved.max(axis) : moved.min(axis)) - plane) <= Support.EPSILON) {
                        faces.add(moved);
                    }
                }
            }
        }

        return faces;
    }

    private static Set<Double> edgeShifts(List<AABB> faces, AABB space, AABB touched, Direction.Axis axis) {
        Set<Double> shifts = new LinkedHashSet<>();
        shifts.add(0d);

        for (AABB part : faces) {
            shifts.add(Faces.snap(part.min(axis) - space.min(axis)));
            shifts.add(Faces.snap(part.max(axis) - space.max(axis)));
        }

        shifts.removeIf(shift -> Math.abs(shift) >= 1 || space.max(axis) + shift <= touched.min(axis) + Support.EPSILON || space.min(axis) + shift >= touched.max(axis) - Support.EPSILON);

        return shifts;
    }

    private static boolean isCovered(List<AABB> faces, AABB box, Direction.Axis first, Direction.Axis second) {
        TreeSet<Double> firstCuts = cuts(faces, box, first);
        TreeSet<Double> secondCuts = cuts(faces, box, second);

        for (double firstCut : firstCuts.headSet(firstCuts.last())) {
            double firstMiddle = (firstCut + firstCuts.higher(firstCut)) * 0.5;

            for (double secondCut : secondCuts.headSet(secondCuts.last())) {
                double secondMiddle = (secondCut + secondCuts.higher(secondCut)) * 0.5;
                boolean held = false;

                for (AABB part : faces) {
                    held |= part.min(first) <= firstMiddle && part.max(first) >= firstMiddle && part.min(second) <= secondMiddle && part.max(second) >= secondMiddle;
                }

                if (!held) return false;
            }
        }

        return true;
    }

    private static TreeSet<Double> cuts(List<AABB> faces, AABB box, Direction.Axis axis) {
        TreeSet<Double> cuts = new TreeSet<>(List.of(box.min(axis), box.max(axis)));

        for (AABB part : faces) {
            for (double cut : new double[]{part.min(axis), part.max(axis)}) {
                if (cut > box.min(axis) + Support.EPSILON && cut < box.max(axis) - Support.EPSILON) {
                    cuts.add(cut);
                }
            }
        }

        return cuts;
    }

    private static void addHangingOffsets(List<Vec3> offsets, BlockPos clicked, Direction face, AABB box, AABB hanging, boolean onGrid) {
        Direction.Axis axis = face.getAxis();
        Direction.Axis first = Faces.first(axis);
        Direction.Axis second = Faces.second(axis);
        int step = face.getAxisDirection().getStep();
        double plane = Faces.plane(clicked, box, face);
        double along = Faces.snap(plane - (step > 0 ? hanging.min(axis) : hanging.max(axis)));
        double firstMin = first.choose(clicked.getX(), clicked.getY(), clicked.getZ()) + box.min(first);
        double firstMax = first.choose(clicked.getX(), clicked.getY(), clicked.getZ()) + box.max(first);
        double secondMin = second.choose(clicked.getX(), clicked.getY(), clicked.getZ()) + box.min(second);
        double secondMax = second.choose(clicked.getX(), clicked.getY(), clicked.getZ()) + box.max(second);

        if (onGrid) {
            addHangingOffset(offsets, Faces.compose(axis, along, first, 0, second, 0));
            return;
        }

        List<Double> firstShifts = frameShifts(hanging, first, firstMin, firstMax);
        List<Double> secondShifts = frameShifts(hanging, second, secondMin, secondMax);
        List<int[]> pairs = new ArrayList<>(firstShifts.size() * secondShifts.size());

        for (int i = 0; i < firstShifts.size(); i++) {
            for (int j = 0; j < secondShifts.size(); j++) {
                pairs.add(new int[]{i, j});
            }
        }

        pairs.sort(Comparator.comparingInt((int[] pair) -> pair[0] + pair[1]).thenComparingDouble(pair -> Math.abs(firstShifts.get(pair[0])) + Math.abs(secondShifts.get(pair[1]))));

        for (int[] pair : pairs) {
            addHangingOffset(offsets, Faces.compose(axis, along, first, firstShifts.get(pair[0]), second, secondShifts.get(pair[1])));
        }
    }

    private static void addHangingOffset(List<Vec3> offsets, Vec3 offset) {
        if (!offsets.contains(offset)) {
            offsets.add(offset);
        }
    }

    private static List<Double> frameShifts(AABB hanging, Direction.Axis lateral, double min, double max) {
        double low = hanging.min(lateral);
        double high = hanging.max(lateral);
        List<Double> shifts = new ArrayList<>(4);

        if (low >= min - Support.EPSILON && high <= max + Support.EPSILON) {
            shifts.add(0.0);
        }

        addFrameShift(shifts, centreShift(hanging, lateral, min, max));
        double toMin = Faces.snap(min - low);
        double toMax = Faces.snap(max - high);
        addFrameShift(shifts, Math.abs(toMin) <= Math.abs(toMax) ? toMin : toMax);
        addFrameShift(shifts, Math.abs(toMin) <= Math.abs(toMax) ? toMax : toMin);
        addFrameShift(shifts, 0);

        return shifts;
    }

    private static double centreShift(AABB hanging, Direction.Axis lateral, double min, double max) {
        return Faces.snap((min + max - hanging.min(lateral) - hanging.max(lateral)) * 0.5);
    }

    private static void addFrameShift(List<Double> shifts, double shift) {
        if (!shifts.contains(shift)) {
            shifts.add(shift);
        }
    }

    @Nullable
    private static AABB frontBox(VoxelShape outline, Direction face, Vec3 hit, AABB clicked) {
        Direction.Axis axis = face.getAxis();
        int step = face.getAxisDirection().getStep();
        double current = step > 0 ? clicked.max(axis) : clicked.min(axis);
        AABB nearest = null;
        double front = current;
        double distance = Double.MAX_VALUE;

        for (AABB box : outline.toAabbs()) {
            double value = step > 0 ? box.max(axis) : box.min(axis);
            double gap = lateralDistance(box, axis, hit);
            boolean further = step > 0 ? value > front + Support.EPSILON : value < front - Support.EPSILON;
            boolean tied = Math.abs(value - front) <= Support.EPSILON && Math.abs(front - current) > Support.EPSILON;
            if (further || tied && gap < distance) {
                front = value;
                nearest = box;
                distance = gap;
            }
        }

        if (nearest == null) return null;
        Vec3 centre = Faces.onPlane(nearest.getCenter().x, nearest.getCenter().y, nearest.getCenter().z, axis, front);
        AABB merged = Faces.boxAt(outline, face, centre);
        return merged == null ? null : Faces.clipObstructed(outline, merged, face);
    }

    private static double lateralDistance(AABB box, Direction.Axis axis, Vec3 hit) {
        double distance = 0;

        for (Direction.Axis other : Direction.Axis.values()) {
            if (other == axis) {
                continue;
            }

            double value = other.choose(hit.x, hit.y, hit.z);
            distance += Math.max(0, Math.max(box.min(other) - value, value - box.max(other)));
        }

        return distance;
    }

    public static boolean isAgainst(Level level, Occupant occupant, Direction face, AABB box) {
        Direction.Axis axis = face.getAxis();
        boolean positive = face.getAxisDirection().getStep() > 0;
        double plane = positive ? box.min(axis) : box.max(axis);

        for (AABB part : occupant.outline(level).toAabbs()) {
            AABB moved = part.move(occupant.pos());
            if (Math.abs((positive ? moved.max(axis) : moved.min(axis)) - plane) > Support.EPSILON) {
                continue;
            }

            boolean overlaps = true;

            for (Direction.Axis lateral : Direction.Axis.values()) {
                overlaps &= lateral == axis || Math.min(moved.max(lateral), box.max(lateral)) - Math.max(moved.min(lateral), box.min(lateral)) > Support.EPSILON;
            }

            if (overlaps) return true;
        }

        return false;
    }

    private static boolean isFirm(Level level, Occupant occupant) {
        return occupant.state().isSolid() || Detection.liesFlat(occupant.state()) || !occupant.support(level, occupant.pos()).isEmpty();
    }

    private static boolean holdsAnything(Level level, BlockPos pos, AABB behind) {
        AABB space = new AABB(pos).deflate(Support.EPSILON);

        for (Occupant occupant : Occupant.in(level, pos)) {
            if (occupant.state().canBeReplaced()) {
                continue;
            }

            for (AABB part : occupant.outline(level).toAabbs()) {
                AABB moved = part.move(occupant.pos());
                if (moved.intersects(space) && moved.intersects(behind)) return true;
            }
        }

        return false;
    }

    public record Hanging(List<Vec3> covered, List<Vec3> offsets, boolean flush) {
    }
}
