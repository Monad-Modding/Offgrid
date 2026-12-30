package dev.tazer.offgrid.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class Surfaces {

    public static Surface surfaceAt(Level level, BlockPos pos, @Nullable Occupant self) {
        VoxelShape outline = Shapes.empty();
        VoxelShape support = Shapes.empty();
        List<Plate> plates = new ArrayList<>();

        for (Occupant occupant : Occupant.in(level, pos)) {
            if (occupant.isSame(self) || givesWay(level, occupant, self)) {
                continue;
            }

            VoxelShape shape = occupant.shifted(level, pos);
            outline = Shapes.or(outline, shape);
            support = Shapes.or(support, occupant.support(level, pos));

            if (Detection.liesFlat(occupant.state()) && !shape.isEmpty()) {
                plates.add(new Plate(shape, Support.direction(occupant.state()).getOpposite()));
            }
        }

        return new Surface(outline, support, plates);
    }

    public static Surface surfaceAt(Level level, BlockPos pos, Direction face, Vec3 location, @Nullable Occupant self) {
        Surface surface = surfaceAt(level, pos, self);
        Vec3 hit = location.subtract(pos.getX(), pos.getY(), pos.getZ());
        VoxelShape touched = Shapes.empty();
        boolean shared = false;

        for (Occupant occupant : Occupant.in(level, pos)) {
            if (occupant.isSame(self) || givesWay(level, occupant, self)) {
                continue;
            }

            VoxelShape shape = occupant.shifted(level, pos);
            boolean covers = face == Direction.UP && Layers.sinks(occupant.state()) && !shape.isEmpty() && shape.min(Direction.Axis.Y) >= hit.y - Support.EPSILON;
            if (covers || Overlays.isSitter(occupant.state()) && !Layers.isLayer(occupant.state()) && !reaches(shape, face, hit)) {
                shared = true;
            } else {
                touched = Shapes.or(touched, shape);
            }
        }

        return shared && reaches(touched, face, hit) ? new Surface(touched, surface.support(), surface.plates()) : surface;
    }

    @Nullable
    public static Occupant topAt(Level level, BlockPos pos, Vec3 location) {
        Vec3 hit = location.subtract(pos.getX(), pos.getY(), pos.getZ());

        for (Occupant occupant : Occupant.in(level, pos)) {
            if (reaches(occupant.outline(level, pos), Direction.UP, hit)) return occupant;
        }

        return null;
    }

    @Nullable
    public static Support.Contact fall(Level level, Support.Contact from) {
        BlockPos pos = from.cell();
        Vec3 hit = from.location().subtract(pos.getX(), pos.getY(), pos.getZ());
        double highest = 0;

        for (Occupant occupant : Occupant.in(level, pos)) {
            if (Layers.sinks(occupant.state())) {
                continue;
            }

            AABB box = Faces.boxAt(occupant.outline(level, pos), Direction.UP, hit);
            if (box != null && box.maxY <= hit.y + Support.EPSILON) {
                highest = Math.max(highest, box.maxY);
            }
        }

        return highest == 0 ? null : new Support.Contact(pos, from.location().with(Direction.Axis.Y, pos.getY() + highest));
    }

    private static boolean reaches(VoxelShape shape, Direction face, Vec3 hit) {
        AABB box = Faces.boxAt(shape, face, hit);
        if (box == null) return false;
        Direction.Axis axis = face.getAxis();
        double plane = face.getAxisDirection().getStep() > 0 ? box.max(axis) : box.min(axis);
        return Math.abs(plane - axis.choose(hit.x, hit.y, hit.z)) <= Support.EPSILON;
    }

    private static boolean givesWay(Level level, Occupant layer, @Nullable Occupant self) {
        if (self == null || !Layers.isLayer(layer.state())) return false;
        return Shapes.joinIsNotEmpty(layer.filled(level, self.pos()), self.filled(level), BooleanOp.AND);
    }

    public static BlockPos touched(BlockPos clicked, Direction face, Vec3 location) {
        double x = location.x - clicked.getX() - face.getStepX() * 2 * Support.EPSILON;
        double y = location.y - clicked.getY() - face.getStepY() * 2 * Support.EPSILON;
        double z = location.z - clicked.getZ() - face.getStepZ() * 2 * Support.EPSILON;
        return clicked.offset(beyond(x), beyond(y), beyond(z));
    }

    private static int beyond(double value) {
        if (value < -Support.EPSILON) return -1;
        return value > 1 + Support.EPSILON ? 1 : 0;
    }

    public static Vec3 nearestOn(Level level, BlockPos clicked, Direction face, Vec3 location, @Nullable Occupant self) {
        Direction.Axis axis = face.getAxis();
        int step = face.getAxisDirection().getStep();
        Vec3 nearest = location;
        double distance = Double.MAX_VALUE;

        for (AABB part : surfaceAt(level, clicked, self).outline().toAabbs()) {
            AABB box = part.move(clicked);
            double plane = step > 0 ? box.max(axis) : box.min(axis);
            if (Math.abs(plane - axis.choose(location.x, location.y, location.z)) > Support.EPSILON) {
                continue;
            }

            Vec3 point = closest(box, location);
            double gap = point.distanceToSqr(location);
            if (gap < distance) {
                nearest = point;
                distance = gap;
            }
        }

        return nearest;
    }

    private static Vec3 closest(AABB box, Vec3 location) {
        return new Vec3(Math.max(box.minX, Math.min(box.maxX, location.x)), Math.max(box.minY, Math.min(box.maxY, location.y)), Math.max(box.minZ, Math.min(box.maxZ, location.z)));
    }

    public static List<Spot> spotsNear(Level level, BlockPos clicked, Direction face, Vec3 location, BlockState state) {
        List<Vec3> points = new ArrayList<>();
        List<Spot> spots = new ArrayList<>();

        for (AABB part : surfaceAt(level, clicked, null).outline().toAabbs()) {
            points.add(closest(part.move(clicked), location).with(face.getAxis(), Faces.plane(clicked, part, face)));
        }

        points.sort(Comparator.comparingDouble(point -> point.distanceToSqr(location)));

        for (Vec3 point : points) {
            Spot spot = spotFor(level, clicked, face, point, state, null);
            if (spot == null) {
                spot = slidOnto(level, clicked, face, point, Support.closed(state));
            }

            if (spot != null) {
                spots.add(spot);
            }
        }

        return spots;
    }

    @Nullable
    private static Spot slidOnto(Level level, BlockPos clicked, Direction face, Vec3 location, BlockState placed) {
        Surface surface = surfaceAt(level, clicked, face, location, null);
        AABB box = Faces.boxAt(surface.outline(), face, location.subtract(clicked.getX(), clicked.getY(), clicked.getZ()));
        if (box == null || Pieces.isFixed(placed)) return null;
        box = Faces.clipObstructed(surface.outline(), box, face);
        Direction.Axis axis = face.getAxis();
        AABB footprint = footprint(placed);
        Vec3 offset = Faces.compose(axis, Faces.depth(box, face), Faces.first(axis), slide(box, Faces.first(axis), footprint), Faces.second(axis), slide(box, Faces.second(axis), footprint));
        if (!backed(level, clicked, surface, clicked.relative(face), footprint, offset, axis, Faces.plane(clicked, box, face), face)) return null;
        Spot spot = Spot.on(clicked, face, offset);

        return hasRoom(level, spot, placed, null) ? spot : null;
    }

    private static double slide(AABB box, Direction.Axis lateral, AABB footprint) {
        double lowest = box.min(lateral) - footprint.min(lateral);
        double highest = box.max(lateral) - footprint.max(lateral);
        return lowest > highest ? (lowest + highest) / 2 : Math.max(lowest, Math.min(highest, 0));
    }

    @Nullable
    public static Spot spotFor(Level level, BlockPos clicked, Direction face, Vec3 location, BlockState state, @Nullable Occupant self) {
        BlockState placed = Support.closed(state);
        Spot own = ownSpot(level, clicked, face, placed);
        if (own != null && hasRoom(level, own, placed, self)) return own;
        Surface surface = surfaceAt(level, clicked, face, location, self);

        for (Vec3 offset : spots(level, clicked, face, location, placed, surface)) {
            Spot spot = Spot.on(clicked, face, offset);
            if (hasRoom(level, spot, placed, self)) return spot;
        }

        if (Pieces.isFixed(placed)) return null;
        Vec3 offset = middleOfOpen(level, clicked, face, location, placed, surface, self);
        Spot middle = offset == null ? null : Spot.on(clicked, face, offset);
        if (middle != null && hasRoom(level, middle, placed, self)) return middle;
        return face == Direction.UP ? overhanging(level, clicked, location, placed, surface, self) : null;
    }

    @Nullable
    private static Spot overhanging(Level level, BlockPos clicked, Vec3 location, BlockState placed, Surface surface, @Nullable Occupant self) {
        AABB box = Faces.boxAt(surface.outline(), Direction.UP, location.subtract(clicked.getX(), clicked.getY(), clicked.getZ()));
        if (box == null || !Overlays.isSitter(placed) || Layers.isLayer(placed)) return null;
        box = Faces.clipObstructed(surface.outline(), box, Direction.UP);
        AABB footprint = footprint(placed);
        Vec3 middle = candidates(box, Direction.Axis.Y, Faces.depth(box, Direction.UP)).get(1);

        for (Direction.Axis axis : List.of(Direction.Axis.X, Direction.Axis.Z)) {
            double width = footprint.max(axis) - footprint.min(axis);
            double room = box.max(axis) - box.min(axis);
            if (width <= room + Support.EPSILON || room < width * 0.75 - Support.EPSILON) {
                continue;
            }

            for (double shift : new double[]{box.min(axis) - footprint.min(axis), box.max(axis) - footprint.max(axis)}) {
                Vec3 offset = middle.with(axis, Faces.snap(shift));
                Spot spot = Spot.on(clicked, Direction.UP, offset);
                if (backed(level, clicked, surface, clicked.above(), footprint, offset, Direction.Axis.Y, Faces.plane(clicked, box, Direction.UP), Direction.UP) && hasRoom(level, spot, placed, self)) return spot;
            }
        }

        return null;
    }

    @Nullable
    private static Spot ownSpot(Level level, BlockPos clicked, Direction face, BlockState placed) {
        if (!Overlays.isSitter(placed)) return null;
        BlockState under = level.getBlockState(clicked);
        Vec3 offset = Offsets.at(level, clicked);
        if (reactsTo(level, clicked, face, placed, under)) return Spot.on(clicked, face, offset == null ? Vec3.ZERO : offset);

        for (Occupant occupant : Occupant.in(level, clicked)) {
            if (occupant.isReal() && !occupant.pos().equals(clicked) && reactsTo(level, occupant.pos(), face, placed, occupant.state())) {
                return Spot.on(occupant.pos(), face, occupant.offset());
            }
        }

        return null;
    }

    public static boolean isSeat(Level level, Occupant under, Occupant block) {
        Direction face = Support.direction(block.state()).getOpposite();
        if (!under.isReal() || !under.pos().relative(face).equals(block.pos()) || !Overlays.isSitter(block.state())) return false;
        return under.offset().equals(block.offset()) && reactsTo(level, under.pos(), face, block.state(), under.state());
    }

    private static boolean reactsTo(Level level, BlockPos pos, Direction face, BlockState placed, BlockState under) {
        if (under.isAir() || Block.isShapeFullBlock(under.getShape(level, pos))) return false;
        BlockState reacting = reaction(level, pos, face, placed, under);
        BlockState plain = reaction(level, pos, face, placed, Blocks.STONE.defaultBlockState());
        return reacting != plain && reacting.is(placed.getBlock()) && plain.is(placed.getBlock());
    }

    private static BlockState reaction(Level level, BlockPos pos, Direction face, BlockState placed, BlockState under) {
        BlockState dry = placed.hasProperty(BlockStateProperties.WATERLOGGED) ? placed.setValue(BlockStateProperties.WATERLOGGED, false) : placed;
        BlockPos aboveWorld = pos.atY(DimensionType.MAX_Y + 2);
        BlockPos home = aboveWorld.relative(face);
        Overlay support = new Overlay(-1, under, Vec3.ZERO, null);
        //? if >=1.21.2 {
        /*return OverlayContext.call(level, aboveWorld, support, () -> Placement.unassisted(level, home, () -> dry.updateShape(level, level, home, face.getOpposite(), aboveWorld, under, level.getRandom())));
        *///?} else {
        return OverlayContext.call(level, aboveWorld, support, () -> Placement.unassisted(level, home, () -> dry.updateShape(face.getOpposite(), under, level, home, aboveWorld)));
        //?}
    }

    private static boolean hasRoom(Level level, Spot spot, BlockState placed, @Nullable Occupant self) {
        return Pieces.fits(level, Occupant.real(spot.cell(), placed, spot.offset()), self, false);
    }

    @Nullable
    private static Vec3 middleOfOpen(Level level, BlockPos clicked, Direction face, Vec3 location, BlockState placed, Surface surface, @Nullable Occupant self) {
        Vec3 hit = location.subtract(clicked.getX(), clicked.getY(), clicked.getZ());
        AABB box = Faces.boxAt(surface.outline(), face, hit);
        if (box == null) return null;
        Direction.Axis axis = face.getAxis();
        Direction.Axis first = Faces.first(axis);
        Direction.Axis second = Faces.second(axis);
        int step = face.getAxisDirection().getStep();
        double plane = step > 0 ? box.max(axis) : box.min(axis);
        AABB footprint = footprint(placed);
        double end = plane + step * (footprint.max(axis) - footprint.min(axis));
        VoxelShape open = Shapes.empty();

        for (AABB part : surface.outline().toAabbs()) {
            double near = step > 0 ? part.max(axis) : part.min(axis);
            if (Math.abs(near - plane) <= Support.EPSILON) {
                open = Shapes.or(open, Faces.flat(part, first, second));
            }
        }

        for (int i = 0; i < 3; i++) {
            BlockPos cell = clicked.relative(face, i);
            if (!level.hasChunkAt(cell)) {
                continue;
            }

            for (Occupant occupant : Occupant.in(level, cell)) {
                if (occupant.isSame(self) || Overlays.isSitter(occupant.state()) || occupant.state().canBeReplaced()) {
                    continue;
                }

                for (AABB part : occupant.outline(level, clicked).toAabbs()) {
                    if (part.max(axis) > Math.min(plane, end) + Support.EPSILON && part.min(axis) < Math.max(plane, end) - Support.EPSILON) {
                        open = Shapes.join(open, Faces.flat(part, first, second), BooleanOp.ONLY_FIRST);
                    }
                }
            }
        }

        List<AABB> rectangles = reachable(Blocklogging.maximalBoxes(open), first.choose(hit.x, hit.y, hit.z), second.choose(hit.x, hit.y, hit.z));
        List<AABB> areas = new ArrayList<>();
        AABB shared = common(rectangles);
        if (shared != null) {
            areas.add(shared);
        }

        if (self != null) {
            rectangles.sort(Comparator.comparingDouble(area -> -area.getXsize() * area.getZsize()));
            areas.addAll(rectangles);
        }

        for (AABB area : areas) {
            Vec3 offset = Faces.compose(axis, Faces.depth(box, face), first, Faces.snap((area.minX + area.maxX) * 0.5 - 0.5), second, Faces.snap((area.minZ + area.maxZ) * 0.5 - 0.5));
            if (footprint.min(first) + first.choose(offset.x, offset.y, offset.z) < area.minX - Support.EPSILON || footprint.max(first) + first.choose(offset.x, offset.y, offset.z) > area.maxX + Support.EPSILON) {
                continue;
            }

            if (footprint.min(second) + second.choose(offset.x, offset.y, offset.z) < area.minZ - Support.EPSILON || footprint.max(second) + second.choose(offset.x, offset.y, offset.z) > area.maxZ + Support.EPSILON) {
                continue;
            }

            if (Block.isShapeFullBlock(surface.outline()) || backed(level, clicked, surface, clicked.relative(face), footprint, offset, axis, Faces.plane(clicked, box, face), face)) return offset;
        }

        return null;
    }

    private static List<AABB> reachable(List<AABB> rectangles, double first, double second) {
        List<AABB> reached = new ArrayList<>();
        AABB nearest = null;
        double distance = Double.MAX_VALUE;

        for (AABB rectangle : rectangles) {
            double gap = Math.max(0, Math.max(rectangle.minX - first, first - rectangle.maxX)) + Math.max(0, Math.max(rectangle.minZ - second, second - rectangle.maxZ));
            if (gap < distance) {
                distance = gap;
                nearest = rectangle;
            }
        }

        if (nearest == null) return reached;
        reached.add(nearest);

        for (int i = 0; i < reached.size(); i++) {
            for (AABB rectangle : rectangles) {
                if (!reached.contains(rectangle) && rectangle.deflate(Support.EPSILON).intersects(reached.get(i))) {
                    reached.add(rectangle);
                }
            }
        }

        return reached;
    }

    @Nullable
    private static AABB common(List<AABB> rectangles) {
        if (rectangles.isEmpty()) return null;
        AABB common = rectangles.get(0);

        for (AABB rectangle : rectangles) {
            if (!common.deflate(Support.EPSILON).intersects(rectangle)) return null;
            common = common.intersect(rectangle);
        }

        return common;
    }

    public static List<Vec3> spots(Level level, BlockPos clicked, Direction face, Vec3 location, BlockState placed, Surface surface) {
        Vec3 hit = location.subtract(clicked.getX(), clicked.getY(), clicked.getZ());
        VoxelShape shape = surface.outline();
        AABB box = Faces.boxAt(shape, face, hit);
        if (box == null) return List.of();
        box = Faces.clipObstructed(shape, box, face);
        Direction.Axis axis = face.getAxis();
        double depth = Faces.depth(box, face);
        if (Block.isShapeFullBlock(shape)) return List.of(Faces.along(axis, depth));
        double plane = Faces.plane(clicked, box, face);
        BlockPos placedPos = clicked.relative(face);
        AABB footprint = footprint(placed);

        if (Pieces.isFixed(placed)) {
            Vec3 spot = Faces.along(axis, depth);
            boolean held = placed.getBlock() instanceof DoorBlock || supportedAt(box, axis, footprint, spot) || centredOn(box, axis, footprint, spot);
            return held && backed(level, clicked, surface, placedPos, footprint, spot, axis, plane, face) ? List.of(spot) : List.of();
        }

        List<Vec3> options = candidates(box, axis, depth);
        List<Vec3> spots = new ArrayList<>(3);
        Vec3 core = core(level, clicked, shape, face, hit, depth);
        boolean cored = core != null && backed(level, clicked, surface, placedPos, footprint, core, axis, plane, face);
        if (cored && covered(shape, face, box, footprint, core)) {
            spots.add(core);
        }

        for (Vec3 option : options) {
            if (supportedAt(box, axis, footprint, option) && !spots.contains(option) && backed(level, clicked, surface, placedPos, footprint, option, axis, plane, face)) {
                spots.add(option);
            }
        }

        if (cored && !spots.contains(core)) {
            spots.add(core);
        }

        for (Vec3 option : options) {
            if (centredOn(box, axis, footprint, option) && !spots.contains(option) && backed(level, clicked, surface, placedPos, footprint, option, axis, plane, face)) {
                spots.add(option);
            }
        }

        for (Vec3 option : options) {
            if (restsOn(box, axis, footprint, option) && !spots.contains(option) && backed(level, clicked, surface, placedPos, footprint, option, axis, plane, face)) {
                spots.add(option);
            }
        }

        return spots;
    }

    public static boolean touches(Level level, BlockPos pos, Direction face, AABB box) {
        Vec3 surface = Vec3.atCenterOf(pos).relative(face.getOpposite(), 0.5);
        return touches(level, new HashMap<>(), face, face.getAxis().choose(surface.x, surface.y, surface.z), box);
    }

    private static boolean touches(Level level, Map<BlockPos, VoxelShape> regions, Direction face, double plane, AABB box) {
        Direction.Axis axis = face.getAxis();
        Direction.Axis first = Faces.first(axis);
        Direction.Axis second = Faces.second(axis);
        int cellAxis = (int) Math.floor(plane - face.getAxisDirection().getStep() * Support.EPSILON);

        for (int firstCell = (int) Math.floor(box.min(first) + Support.EPSILON); firstCell <= (int) Math.floor(box.max(first) - Support.EPSILON); firstCell++) {
            for (int secondCell = (int) Math.floor(box.min(second) + Support.EPSILON); secondCell <= (int) Math.floor(box.max(second) - Support.EPSILON); secondCell++) {
                BlockPos cell = cellAt(axis, cellAxis, first, firstCell, second, secondCell);
                if (!level.hasChunkAt(cell)) {
                    continue;
                }

                double minFirst = Math.max(box.min(first), firstCell) - firstCell + Support.EPSILON;
                double maxFirst = Math.min(box.max(first), firstCell + 1) - firstCell - Support.EPSILON;
                double minSecond = Math.max(box.min(second), secondCell) - secondCell + Support.EPSILON;
                double maxSecond = Math.min(box.max(second), secondCell + 1) - secondCell - Support.EPSILON;
                if (maxFirst <= minFirst || maxSecond <= minSecond) {
                    continue;
                }

                VoxelShape area = Shapes.box(minFirst, 0, minSecond, maxFirst, 1, maxSecond);
                if (Shapes.joinIsNotEmpty(area, regionAt(level, regions, cell, face, plane), BooleanOp.AND)) return true;
            }
        }

        return false;
    }

    private static VoxelShape regionAt(Level level, Map<BlockPos, VoxelShape> regions, BlockPos cell, Direction face, double plane) {
        VoxelShape cached = regions.get(cell);
        if (cached != null) return cached;
        Direction.Axis axis = face.getAxis();
        Direction.Axis first = Faces.first(axis);
        Direction.Axis second = Faces.second(axis);
        int step = face.getAxisDirection().getStep();
        double at = plane - axis.choose(cell.getX(), cell.getY(), cell.getZ());
        Surface surface = surfaceAt(level, cell, null);
        VoxelShape faced = Shapes.empty();

        for (AABB box : surface.outline().toAabbs()) {
            if (Math.abs((step > 0 ? box.max(axis) : box.min(axis)) - at) <= Support.EPSILON) {
                faced = Shapes.or(faced, Faces.flat(box, first, second));
            }
        }

        VoxelShape region = faced;

        if (!faced.isEmpty()) {
            double inside = at - step * Support.EPSILON * 2;
            VoxelShape held = Shapes.empty();

            for (AABB box : surface.support().toAabbs()) {
                if (box.min(axis) <= inside && inside <= box.max(axis)) {
                    held = Shapes.or(held, Faces.flat(box, first, second));
                }
            }

            for (Plate plate : surface.plates()) {
                if (plate.face() != face) {
                    continue;
                }

                for (AABB box : plate.shape().toAabbs()) {
                    if (box.min(axis) <= inside && inside <= box.max(axis)) {
                        held = Shapes.or(held, Faces.flat(box, first, second));
                    }
                }
            }

            region = Shapes.join(faced, held, BooleanOp.AND);
        }

        regions.put(cell, region);

        return region;
    }

    private static BlockPos cellAt(Direction.Axis axis, int axisValue, Direction.Axis first, int firstValue, Direction.Axis second, int secondValue) {
        int[] values = new int[3];
        values[axis.ordinal()] = axisValue;
        values[first.ordinal()] = firstValue;
        values[second.ordinal()] = secondValue;

        return new BlockPos(values[0], values[1], values[2]);
    }

    @Nullable
    public static Vec3 restingFor(Level level, BlockPos clicked, Direction face, Vec3 location, BlockState placed, Surface surface, Vec3 offset) {
        Vec3 hit = location.subtract(clicked.getX(), clicked.getY(), clicked.getZ());
        VoxelShape shape = surface.outline();
        if (Block.isShapeFullBlock(shape)) return null;
        AABB box = Faces.boxAt(shape, face, hit);
        if (box == null) return null;
        Direction.Axis axis = face.getAxis();
        Vec3 candidate = switch (axis) {
            case X -> new Vec3(Faces.depth(box, face), offset.y, offset.z);
            case Y -> new Vec3(offset.x, Faces.depth(box, face), offset.z);
            case Z -> new Vec3(offset.x, offset.y, Faces.depth(box, face));
        };
        AABB footprint = footprint(placed);
        if (!restsOn(box, axis, footprint, candidate)) return null;
        if (backed(level, clicked, surface, clicked.relative(face), footprint, candidate, axis, Faces.plane(clicked, box, face), face)) return candidate;
        return null;
    }

    private static boolean restsOn(AABB box, Direction.Axis axis, AABB footprint, Vec3 candidate) {
        for (Direction.Axis lateral : Direction.Axis.values()) {
            if (lateral == axis) {
                continue;
            }

            double shift = lateral.choose(candidate.x, candidate.y, candidate.z);
            boolean within = footprint.min(lateral) + shift >= box.min(lateral) - Support.EPSILON && footprint.max(lateral) + shift <= box.max(lateral) + Support.EPSILON;
            boolean centred = Math.abs((footprint.min(lateral) + footprint.max(lateral)) / 2 + shift - (box.min(lateral) + box.max(lateral)) / 2) <= Support.EPSILON;
            if (!within && !centred) return false;
        }

        return true;
    }

    private static boolean backed(Level level, BlockPos clicked, Surface surface, BlockPos placedPos, AABB footprint, Vec3 candidate, Direction.Axis axis, double plane, Direction face) {
        Vec3 centre = footprint.getCenter();
        Vec3 point = Faces.onPlane(placedPos.getX() + centre.x + candidate.x, placedPos.getY() + centre.y + candidate.y, placedPos.getZ() + centre.z + candidate.z, axis, plane);
        return supports(level, clicked, surface, point, face);
    }

    @Nullable
    public static Vec3 centreOn(Level level, BlockPos clicked, Direction face, Vec3 location, BlockState placed) {
        Vec3 hit = location.subtract(clicked.getX(), clicked.getY(), clicked.getZ());
        VoxelShape shape = surfaceAt(level, clicked, null).outline();
        AABB box = Faces.boxAt(shape, face, hit);
        if (box == null) return null;
        box = Faces.clipObstructed(shape, box, face);
        Direction.Axis axis = face.getAxis();

        if (Block.isShapeFullBlock(shape)) return Vec3.ZERO;
        AABB footprint = footprint(placed);
        List<Vec3> options = candidates(box, axis, 0);
        for (Vec3 candidate : options) {
            if (supportedAt(box, axis, footprint, candidate)) return candidate;
        }

        for (Vec3 candidate : options) {
            if (centredOn(box, axis, footprint, candidate)) return candidate;
        }

        return null;
    }

    public static List<Vec3> centresOn(Level level, BlockPos clicked, Direction face, Vec3 location, BlockState placed) {
        List<Vec3> centres = new ArrayList<>(2);
        Vec3 centred = centreOn(level, clicked, face, location, placed);
        centres.add(centred == null ? Vec3.ZERO : centred);
        addCore(level, clicked, centres, surfaceAt(level, clicked, null).outline(), face, location.subtract(clicked.getX(), clicked.getY(), clicked.getZ()), 0);

        return centres;
    }

    private static List<Vec3> candidates(AABB box, Direction.Axis axis, double depth) {
        Direction.Axis first = Faces.first(axis);
        Direction.Axis second = Faces.second(axis);
        List<Vec3> options = new ArrayList<>(2);
        options.add(Faces.compose(axis, depth, first, 0, second, 0));
        options.add(Faces.compose(axis, depth, first, Faces.snap(midpoint(box, first)), second, Faces.snap(midpoint(box, second))));

        return options;
    }

    private static void addCore(Level level, BlockPos clicked, List<Vec3> options, VoxelShape shape, Direction face, Vec3 hit, double depth) {
        Vec3 core = core(level, clicked, shape, face, hit, depth);
        if (core != null && !options.contains(core)) {
            options.add(core);
        }
    }

    @Nullable
    private static Vec3 core(Level level, BlockPos clicked, VoxelShape shape, Direction face, Vec3 hit, double depth) {
        AABB merged = Faces.boxAt(shape, face, hit);
        if (merged == null) return null;
        Direction.Axis axis = face.getAxis();
        Direction.Axis first = Faces.first(axis);
        Direction.Axis second = Faces.second(axis);
        int step = face.getAxisDirection().getStep();
        double surface = step > 0 ? merged.max(axis) : merged.min(axis);
        VoxelShape region = Shapes.empty();
        VoxelShape cover = Shapes.empty();

        for (AABB box : shape.toAabbs()) {
            double near = step > 0 ? box.max(axis) : box.min(axis);
            double far = step > 0 ? box.min(axis) : box.max(axis);

            if (Math.abs(near - surface) <= Support.EPSILON && box.min(first) >= merged.min(first) - Support.EPSILON && box.max(first) <= merged.max(first) + Support.EPSILON && box.min(second) >= merged.min(second) - Support.EPSILON && box.max(second) <= merged.max(second) + Support.EPSILON) {
                region = Shapes.or(region, Faces.flat(box, first, second));
            } else if (Math.abs(far - surface) <= Support.EPSILON) {
                cover = Shapes.or(cover, Faces.flat(box, first, second));
            }
        }

        region = Shapes.join(region, cover, BooleanOp.ONLY_FIRST);
        if (region.isEmpty()) return null;
        List<AABB> rectangles = Blocklogging.maximalBoxes(region);
        if (rectangles.size() < 2) return isPost(level, clicked, face, hit) ? Faces.along(axis, depth) : null;
        AABB common = common(rectangles);
        return common == null ? null : Faces.compose(axis, depth, first, Faces.snap((common.minX + common.maxX) * 0.5 - 0.5), second, Faces.snap((common.minZ + common.maxZ) * 0.5 - 0.5));
    }

    private static boolean isPost(Level level, BlockPos pos, Direction face, Vec3 hit) {
        if (face.getAxis().isHorizontal()) return false;

        for (Occupant occupant : Occupant.in(level, pos)) {
            if (Connections.isConnector(occupant.state()) && reaches(occupant.outline(level, pos), face, hit)) return true;
        }

        return false;
    }

    private static boolean centredOn(AABB box, Direction.Axis axis, AABB footprint, Vec3 candidate) {
        for (Direction.Axis lateral : Direction.Axis.values()) {
            if (lateral == axis) {
                continue;
            }

            double shift = lateral.choose(candidate.x, candidate.y, candidate.z);
            double placed = (footprint.min(lateral) + footprint.max(lateral)) / 2 + shift;
            double surface = (box.min(lateral) + box.max(lateral)) / 2;
            if (Math.abs(placed - surface) > 1 / 32d + Support.EPSILON) return false;
        }

        return true;
    }

    private static boolean covered(VoxelShape shape, Direction face, AABB box, AABB footprint, Vec3 spot) {
        Direction.Axis axis = face.getAxis();
        Direction.Axis first = Faces.first(axis);
        Direction.Axis second = Faces.second(axis);
        boolean positive = face.getAxisDirection().getStep() > 0;
        VoxelShape open = Faces.flat(footprint.move(spot), first, second);

        for (AABB part : shape.toAabbs()) {
            if (Math.abs((positive ? part.max(axis) : part.min(axis)) - (positive ? box.max(axis) : box.min(axis))) <= Support.EPSILON) {
                open = Shapes.join(open, Faces.flat(part, first, second), BooleanOp.ONLY_FIRST);
            }
        }

        return open.isEmpty();
    }

    private static boolean supportedAt(AABB box, Direction.Axis axis, AABB footprint, Vec3 candidate) {
        for (Direction.Axis lateral : Direction.Axis.values()) {
            if (lateral == axis) {
                continue;
            }

            double shift = lateral.choose(candidate.x, candidate.y, candidate.z);
            if (footprint.min(lateral) + shift < box.min(lateral) - Support.EPSILON) return false;
            if (footprint.max(lateral) + shift > box.max(lateral) + Support.EPSILON) return false;
        }

        return true;
    }

    private static double midpoint(AABB box, Direction.Axis lateral) {
        return (box.min(lateral) + box.max(lateral)) * 0.5 - 0.5;
    }

    public static boolean supports(Level level, Vec3 point, Direction face) {
        return supports(level, null, null, point, face);
    }

    private static boolean supports(Level level, @Nullable BlockPos known, @Nullable Surface knownSurface, Vec3 point, Direction face) {
        Direction.Axis axis = face.getAxis();
        Direction.Axis first = Faces.first(axis);
        Direction.Axis second = Faces.second(axis);
        int[] base = new int[3];
        base[axis.ordinal()] = (int) Math.floor(axis.choose(point.x, point.y, point.z) - face.getAxisDirection().getStep() * Support.EPSILON);

        for (int firstCell : spanned(first.choose(point.x, point.y, point.z))) {
            for (int secondCell : spanned(second.choose(point.x, point.y, point.z))) {
                base[first.ordinal()] = firstCell;
                base[second.ordinal()] = secondCell;
                BlockPos cell = new BlockPos(base[0], base[1], base[2]);
                if (!level.hasChunkAt(cell)) {
                    continue;
                }

                Surface surface = knownSurface != null && cell.equals(known) ? knownSurface : surfaceAt(level, cell, null);
                if (backs(surface, point.subtract(cell.getX(), cell.getY(), cell.getZ()), face)) return true;
            }
        }

        return false;
    }

    private static int[] spanned(double value) {
        int floor = (int) Math.floor(value);
        double fraction = value - floor;
        if (fraction <= Support.EPSILON) return new int[]{floor, floor - 1};
        if (fraction >= 1 - Support.EPSILON) return new int[]{floor, floor + 1};
        return new int[]{floor};
    }

    private static boolean backs(Surface surface, Vec3 local, Direction face) {
        Direction.Axis axis = face.getAxis();
        int step = face.getAxisDirection().getStep();
        double at = axis.choose(local.x, local.y, local.z);
        boolean faced = false;

        for (AABB box : surface.outline().toAabbs()) {
            double value = step > 0 ? box.max(axis) : box.min(axis);
            if (Math.abs(value - at) <= Support.EPSILON && Faces.within(box, axis, local)) {
                faced = true;
                break;
            }
        }

        if (!faced) return false;
        double inside = at - step * Support.EPSILON * 2;
        if (contains(surface.support(), axis, inside, local)) return true;

        for (Plate plate : surface.plates()) {
            if (plate.face() == face && contains(plate.shape(), axis, inside, local)) return true;
        }

        return false;
    }

    private static boolean contains(VoxelShape shape, Direction.Axis axis, double inside, Vec3 local) {
        for (AABB box : shape.toAabbs()) {
            if (inside > box.min(axis) && inside < box.max(axis) && Faces.within(box, axis, local)) return true;
        }

        return false;
    }

    private static AABB footprint(BlockState state) {
        VoxelShape shape = OverlayShapes.still(state);
        return shape.isEmpty() ? new AABB(0.25, 0.25, 0.25, 0.75, 0.75, 0.75) : shape.bounds();
    }

    public record Surface(VoxelShape outline, VoxelShape support, List<Plate> plates) {
    }

    public record Plate(VoxelShape shape, Direction face) {
    }
}
