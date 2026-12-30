package dev.tazer.offgrid.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

public class Offsets {

    @Nullable
    public static Vec3 at(@Nullable BlockGetter getter, BlockPos pos) {
        Cell cell = OffgridLevel.findCell(getter, pos);
        return cell == null ? null : cell.offset();
    }

    @Nullable
    public static Vec3 of(@Nullable BlockGetter getter, BlockPos pos, BlockState state) {
        OffgridLevel offgrid = OffgridLevel.find(getter);
        if (offgrid == null) return null;
        Cell cell = offgrid.getCell(pos.getX(), pos.getY(), pos.getZ());
        if (cell == null || cell.offset() == null || OverlayContext.isActiveAt(getter, pos) || isOffThread(getter)) return null;
        return getter.getBlockState(pos).is(state.getBlock()) ? cell.offset() : null;
    }

    public static Vec3 current(Level level, BlockPos pos) {
        OverlayContext.Frame frame = OverlayContext.at(level, pos);
        if (frame != null && frame.getOverlay() != null) return frame.getOverlay().getOffset();
        Vec3 offset = at(level, pos);
        return offset == null ? Vec3.ZERO : offset;
    }

    public static Vec3 ofHitbox(BlockGetter getter, BlockPos pos, BlockState state) {
        if (!state.hasOffsetFunction() && at(getter, pos) == null || isOffThread(getter)) return Vec3.ZERO;
        VoxelShape shape = OverlayContext.outside(() -> state.getShape(getter, pos, CollisionContext.empty()));
        VoxelShape still = OverlayShapes.still(state);
        if (shape.isEmpty() || still.isEmpty()) return Vec3.ZERO;
        AABB bounds = shape.bounds();
        AABB stillBounds = still.bounds();
        return new Vec3(bounds.minX - stillBounds.minX, bounds.minY - stillBounds.minY, bounds.minZ - stillBounds.minZ);
    }

    public static Vec3 ofModel(BlockGetter getter, BlockPos pos, BlockState state) {
        Vec3 shift = shift(getter, pos, state);
        Vec3 random = state.hasOffsetFunction() ? random(getter, pos, state) : Vec3.ZERO;
        return shift == null ? random : random.add(shift);
    }

    @Nullable
    public static Vec3 shift(@Nullable BlockGetter getter, BlockPos pos, BlockState state) {
        Vec3 offset = of(getter, pos, state);
        if (getter == null || !state.hasOffsetFunction() || isOffThread(getter)) return offset;
        boolean upper = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
        BlockPos support = upper ? pos.below(2) : pos.below();
        if (getter.isOutsideBuildHeight(support)) return offset;

        BlockState below = getter.getBlockState(support);
        if (below.isAir() || !below.getBlock().hasDynamicShape() && below.isCollisionShapeFullBlock(getter, pos.below())) return offset;
        if (getter instanceof LonePlace || Support.direction(state) == Direction.UP) return offset;

        Map<Standing, Vec3> known = Scope.get(Scope.KNOWN_SHIFTS);
        if (known == null) return Scope.with(Scope.KNOWN_SHIFTS, new HashMap<>(), () -> rest(getter, pos, state, offset, support, below));
        Standing standing = new Standing(pos.immutable(), state, offset);
        if (known.containsKey(standing)) return known.get(standing);
        Vec3 shift = rest(getter, pos, state, offset, support, below);
        known.put(standing, shift);
        return shift;
    }

    @Nullable
    private static Vec3 rest(BlockGetter getter, BlockPos pos, BlockState state, @Nullable Vec3 offset, BlockPos support, BlockState below) {
        if (below.isCollisionShapeFullBlock(getter, pos.below())) return offset;
        Vec3 random = random(getter, pos, state);
        if (random.x == 0 && random.z == 0) return offset;
        Vec3 from = offset == null ? Vec3.ZERO : offset;
        AABB footprint = state.getShape(EmptyBlockGetter.INSTANCE, pos, CollisionContext.empty()).bounds();
        if (!wanders(footprint)) return from.subtract(random.x, 0, random.z);

        for (AABB box : below.getShape(getter, support, CollisionContext.empty()).toAabbs()) {
            if (box.minX > 0.5 + from.x || box.maxX < 0.5 + from.x || box.minZ > 0.5 + from.z || box.maxZ < 0.5 + from.z) {
                continue;
            }

            double x = within(random.x, box.minX - from.x, box.maxX - from.x, footprint.getXsize());
            double z = within(random.z, box.minZ - from.z, box.maxZ - from.z, footprint.getZsize());
            return x == random.x && z == random.z ? offset : from.add(x - random.x, 0, z - random.z);
        }

        return offset;
    }

    @Nullable
    public static Vec3 shapeShift(BlockGetter getter, BlockPos pos, BlockState state, VoxelShape shape) {
        AABB plain = state.getShape(EmptyBlockGetter.INSTANCE, pos, CollisionContext.empty()).bounds();
        if (!plain.equals(shape.bounds())) return null;
        return wanders(plain) ? shift(getter, pos, state) : of(getter, pos, state);
    }

    public static boolean isOffThread(BlockGetter getter) {
        return getter instanceof ServerLevel level && !level.getServer().isSameThread();
    }

    private static boolean wanders(AABB bounds) {
        return Math.abs(bounds.getCenter().x - 0.5) > Support.EPSILON || Math.abs(bounds.getCenter().z - 0.5) > Support.EPSILON;
    }

    public static boolean areLevel(Level level, BlockPos pos, BlockPos other) {
        Placement.Plan plan = Placement.active();
        Vec3 mine = plan != null && plan.getLevel() == level && plan.getCell().equals(pos) ? plan.getOffset() : at(level, pos);
        Vec3 theirs = at(level, other);
        return (mine == null ? Vec3.ZERO : mine).equals(theirs == null ? Vec3.ZERO : theirs);
    }

    private static Vec3 random(BlockGetter getter, BlockPos pos, BlockState state) {
        //? if >=1.21.2 {
        /*return state.getOffset(pos);
        *///?} else {
        return Scope.with(Scope.SUPPRESSED_OFFSETS, Boolean.TRUE, () -> state.getOffset(getter, pos));
        //?}
    }

    private static double within(double random, double min, double max, double width) {
        double slack = Math.min(width, 1) * 0.5;
        double low = min + slack - 0.5;
        double high = max - slack - 0.5;
        return low > high ? (low + high) * 0.5 : Math.max(low, Math.min(high, random));
    }

    public static void set(ServerLevel level, BlockPos pos, @Nullable Vec3 offset) {
        Vec3 stored = offset == null || Overlays.isZero(offset) ? null : offset;
        OffgridLevel.of(level).update(pos, cell -> cell.withOffset(stored));
    }

    public static boolean movedIntoSupport(BlockGetter level, BlockPos pos, BlockState state) {
        Vec3 offset = of(level, pos, state);
        return offset != null && movedIntoSupport(state, offset);
    }

    public static boolean movedIntoSupport(BlockState state, Vec3 offset) {
        Direction support = Support.direction(state);
        double along = support.getAxis().choose(offset.x, offset.y, offset.z);
        return support.getAxisDirection().getStep() < 0 ? along < -Support.EPSILON : along > Support.EPSILON;
    }

    public static boolean isSuppressed() {
        return Scope.get(Scope.SUPPRESSED_OFFSETS);
    }

    public static void suppress(Runnable action) {
        Scope.run(Scope.SUPPRESSED_OFFSETS, Boolean.TRUE, action);
    }

    public static boolean isReadingSource() {
        return Scope.get(Scope.READING_SOURCE);
    }

    public static int relocatedSignal(Level level, BlockPos pos, Direction direction, boolean direct, int original) {
        int best = original;

        for (Direction side : Direction.values()) {
            BlockPos neighbour = pos.relative(side);
            if (at(level, neighbour) == null || !level.hasChunkAt(neighbour)) {
                continue;
            }

            BlockState state = level.getBlockState(neighbour);
            if (!state.isSignalSource() || Support.direction(state) != side.getOpposite() || !movedIntoSupport(level, neighbour, state)) {
                continue;
            }

            int signal = Scope.with(Scope.READING_SOURCE, Boolean.TRUE, () -> direct ? state.getDirectSignal(level, neighbour, direction) : state.getSignal(level, neighbour, direction));
            best = Math.max(best, signal);
        }

        return best;
    }

    public static boolean hostsRelocatedSource(Level level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockPos neighbour = pos.relative(side);
            if (at(level, neighbour) == null || !level.hasChunkAt(neighbour)) {
                continue;
            }

            BlockState state = level.getBlockState(neighbour);
            if (state.isSignalSource() && Support.direction(state) == side.getOpposite() && movedIntoSupport(level, neighbour, state)) return true;
        }

        return false;
    }

    public record Standing(BlockPos pos, BlockState state, @Nullable Vec3 offset) {
    }
}
