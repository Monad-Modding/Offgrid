package dev.tazer.offgrid.world;

import dev.tazer.offgrid.OffgridSettings;
import dev.tazer.offgrid.OffgridTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

public class Blocklogging {

    private static final Blocklog INVALID = new Blocklog(Shapes.empty(), Shapes.empty(), Shapes.empty(), List.of());
    private static final Map<Key, Blocklog> CACHE = new ConcurrentHashMap<>();
    private static final List<Predicate<BlockState>> HOSTS = new CopyOnWriteArrayList<>();

    public static void addBlockloggable(Predicate<BlockState> host) {
        HOSTS.add(host);
    }

    public static boolean canBlocklog(BlockState state) {
        if (state.is(OffgridTags.NEVER_OFFGRID) || Detection.isPart(state)) return false;
        return state.is(OffgridTags.CAN_BLOCKLOG) || OffgridSettings.detects() && Detection.joins(state);
    }

    public static boolean isBlockloggable(BlockState state) {
        if (state.isAir() || state.is(OffgridTags.NEVER_OFFGRID)) return false;
        if (state.is(OffgridTags.BLOCKLOGGABLE)) return true;

        for (Predicate<BlockState> host : HOSTS) {
            if (host.test(state)) return true;
        }

        return false;
    }

    public static boolean isFreeStanding(BlockState state, Vec3 offset) {
        return Overlays.isZero(offset) && canBlocklog(state);
    }

    public static boolean isAxial(BlockState state) {
        return canBlocklog(state) && state.hasProperty(BlockStateProperties.AXIS);
    }

    public static boolean allowsOffset(BlockState state, Vec3 offset) {
        if (Overlays.isZero(offset)) return true;
        if (Layers.isLayer(state)) return offset.x == 0 && offset.z == 0;
        if (!isAxial(state)) return false;
        Direction.Axis axis = state.getValue(BlockStateProperties.AXIS);
        return Math.abs(axis.choose(offset.x, offset.y, offset.z)) <= Support.EPSILON;
    }

    public static Vec3 lateral(BlockState state, Vec3 offset) {
        if (!canBlocklog(state)) return offset;
        if (!isAxial(state)) return Vec3.ZERO;
        return switch (state.getValue(BlockStateProperties.AXIS)) {
            case X -> new Vec3(0, offset.y, offset.z);
            case Y -> new Vec3(offset.x, 0, offset.z);
            case Z -> new Vec3(offset.x, offset.y, 0);
        };
    }

    @Nullable
    public static Blocklog of(BlockState state, BlockState host) {
        return of(state, host, Vec3.ZERO);
    }

    @Nullable
    public static Blocklog of(BlockState state, BlockState host, Vec3 offset) {
        return of(state, host, offset, Vec3.ZERO);
    }

    @Nullable
    public static Blocklog of(BlockState state, BlockState host, Vec3 offset, Vec3 hostOffset) {
        if (!allowsOffset(state, offset)) return null;

        if (Layers.isLayer(state)) {
            if (!Layers.isHost(host)) return null;
        } else if (!canBlocklog(state) || !isBlockloggable(host)) {
            return null;
        }

        Blocklog cut = CACHE.computeIfAbsent(new Key(state, host, offset, hostOffset), key -> Layers.isLayer(key.state()) ? computeLayer(key.state(), key.host(), key.offset(), key.hostOffset()) : compute(key.state(), key.host(), key.offset()));
        return cut == INVALID ? null : cut;
    }

    @Nullable
    public static Blocklog at(BlockGetter getter, BlockPos host, BlockState state, Vec3 offset) {
        if (!canBlocklog(state) && !Layers.isLayer(state) || !allowsOffset(state, offset)) return null;
        BlockState hostState = hostState(getter, host);
        return of(state, hostState, offset, Layers.isLayer(state) ? Offsets.ofHitbox(getter, host, hostState) : Vec3.ZERO);
    }

    @Nullable
    public static Blocklog at(BlockGetter getter, BlockPos host, Overlay overlay) {
        return at(getter, host, overlay.getState(), overlay.getOffset());
    }

    public static BlockState hostState(BlockGetter getter, BlockPos host) {
        if (getter instanceof Level level) return Covers.raw(level, host, OffgridLevel.of(level).getRealState(host));
        return OverlayContext.outside(() -> Covers.raw(getter, host, getter.getBlockState(host)));
    }

    @Nullable
    public static BlockState refit(Level level, BlockPos host, Overlay overlay, BlockState requested) {
        if (at(level, host, overlay) == null || at(level, host, requested, overlay.getOffset()) != null) return requested;
        BlockState straight = Connections.straight(requested);
        return at(level, host, straight, overlay.getOffset()) == null ? null : straight;
    }

    private static Blocklog compute(BlockState state, BlockState host, Vec3 offset) {
        VoxelShape hostShape = host.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
        VoxelShape outline = moved(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty()), offset);
        if (hostShape.isEmpty()) return INVALID;
        if (outline.isEmpty()) return INVALID;
        if (Block.isShapeFullBlock(hostShape)) return INVALID;
        if (!inside(outline.bounds())) return INVALID;
        VoxelShape cutOutline = Shapes.join(outline, hostShape, BooleanOp.ONLY_FIRST);
        if (cutOutline.isEmpty()) return INVALID;

        if (isAxial(state)) {
            if (thins(outline, hostShape)) return INVALID;
        } else if (!Connections.isConnector(state) && cutOutline.max(Direction.Axis.Y) < outline.max(Direction.Axis.Y) - Support.EPSILON) {
            return INVALID;
        }

        VoxelShape collision = moved(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty()), offset);
        VoxelShape support = moved(state.getBlockSupportShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), offset);
        List<AABB> open = new ArrayList<>();

        for (AABB box : Shapes.join(Shapes.block(), hostShape, BooleanOp.ONLY_FIRST).toAabbs()) {
            open.add(box.move(-offset.x, -offset.y, -offset.z));
        }

        return new Blocklog(cutOutline, cut(collision, capped(hostShape)), cut(support, hostShape), List.copyOf(open));
    }

    private static Blocklog computeLayer(BlockState state, BlockState host, Vec3 offset, Vec3 hostOffset) {
        VoxelShape hostOutline = moved(OverlayShapes.still(host), hostOffset);
        VoxelShape outline = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
        if (outline.isEmpty()) return INVALID;
        if (Block.isShapeFullBlock(hostOutline)) return INVALID;
        if (outline.min(Direction.Axis.Y) > Support.EPSILON) return INVALID;
        if (offset.y > 0 && !Layers.hasStep(hostOutline, offset.y)) return INVALID;
        VoxelShape cutOutline = cut(moved(outline, offset), hostOutline);
        if (cutOutline.isEmpty()) return INVALID;
        VoxelShape collision = moved(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty()), offset);
        VoxelShape support = moved(state.getBlockSupportShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), offset);
        return new Blocklog(cutOutline, collision, cut(support, hostOutline), new Layers.HostOutline(moved(hostOutline, offset.reverse()).toAabbs()));
    }

    private static VoxelShape capped(VoxelShape host) {
        VoxelShape capped = host;

        for (AABB box : host.toAabbs()) {
            if (box.maxY >= 1 - Support.EPSILON) {
                capped = Shapes.or(capped, Shapes.box(box.minX, 1, box.minZ, box.maxX, 2, box.maxZ));
            }
        }

        return capped;
    }

    private static VoxelShape moved(VoxelShape shape, Vec3 offset) {
        return shape.isEmpty() || Overlays.isZero(offset) ? shape : shape.move(offset.x, offset.y, offset.z);
    }

    private static boolean inside(AABB bounds) {
        return bounds.minX >= -Support.EPSILON && bounds.minY >= -Support.EPSILON && bounds.minZ >= -Support.EPSILON && bounds.maxX <= 1 + Support.EPSILON && bounds.maxY <= 1 + Support.EPSILON && bounds.maxZ <= 1 + Support.EPSILON;
    }

    private static VoxelShape cut(VoxelShape shape, VoxelShape host) {
        return shape.isEmpty() ? shape : Shapes.join(shape, host, BooleanOp.ONLY_FIRST);
    }

    public static List<AABB> maximalBoxes(VoxelShape shape) {
        List<AABB> boxes = shape.toAabbs();
        double[] xs = coordinates(boxes, Direction.Axis.X);
        double[] ys = coordinates(boxes, Direction.Axis.Y);
        double[] zs = coordinates(boxes, Direction.Axis.Z);
        List<AABB> maximal = new ArrayList<>();
        if (xs.length < 2 || ys.length < 2 || zs.length < 2) return maximal;
        Occupancy occupancy = new Occupancy(boxes, xs, ys, zs);

        for (int x0 = 0; x0 < xs.length; x0++) {
            for (int x1 = x0 + 1; x1 < xs.length; x1++) {
                for (int y0 = 0; y0 < ys.length; y0++) {
                    for (int y1 = y0 + 1; y1 < ys.length; y1++) {
                        for (int z0 = 0; z0 < zs.length; z0++) {
                            for (int z1 = z0 + 1; z1 < zs.length; z1++) {
                                if (occupancy.isFull(x0, x1, y0, y1, z0, z1) && !occupancy.canGrow(x0, x1, y0, y1, z0, z1)) {
                                    maximal.add(new AABB(xs[x0], ys[y0], zs[z0], xs[x1], ys[y1], zs[z1]));
                                }
                            }
                        }
                    }
                }
            }
        }

        return maximal;
    }

    private static double[] coordinates(List<AABB> boxes, Direction.Axis axis) {
        TreeSet<Double> values = new TreeSet<>();

        for (AABB box : boxes) {
            values.add(box.min(axis));
            values.add(box.max(axis));
        }

        double[] sorted = new double[values.size()];
        int index = 0;

        for (double value : values) {
            sorted[index++] = value;
        }

        return sorted;
    }

    private static boolean thins(VoxelShape shape, VoxelShape host) {
        for (AABB box : maximalBoxes(shape)) {
            VoxelShape rest = Shapes.join(Shapes.create(box), host, BooleanOp.ONLY_FIRST);
            if (!rest.isEmpty() && !keepsWidth(box, maximalBoxes(rest))) return true;
        }

        return false;
    }

    private static boolean keepsWidth(AABB box, List<AABB> pieces) {
        for (AABB piece : pieces) {
            boolean whole = true;

            for (Direction.Axis axis : Direction.Axis.values()) {
                whole &= spans(box, axis) || Math.abs(piece.min(axis) - box.min(axis)) <= Support.EPSILON && Math.abs(piece.max(axis) - box.max(axis)) <= Support.EPSILON;
            }

            if (whole) return true;
        }

        return false;
    }

    private static boolean spans(AABB box, Direction.Axis axis) {
        return box.min(axis) <= Support.EPSILON || box.max(axis) >= 1 - Support.EPSILON;
    }

    public record Blocklog(VoxelShape outline, VoxelShape collision, VoxelShape support, List<AABB> open) {
    }

    public record Key(BlockState state, BlockState host, Vec3 offset, Vec3 hostOffset) {
    }

    public static class Occupancy {

        private final int sizeY;
        private final int sizeZ;
        private final int lastX;
        private final int lastY;
        private final int lastZ;
        private final int[] sums;

        private Occupancy(List<AABB> boxes, double[] xs, double[] ys, double[] zs) {
            this.sizeY = ys.length;
            this.sizeZ = zs.length;
            this.lastX = xs.length - 1;
            this.lastY = ys.length - 1;
            this.lastZ = zs.length - 1;
            this.sums = new int[xs.length * ys.length * zs.length];

            for (int x = 1; x < xs.length; x++) {
                double centreX = (xs[x - 1] + xs[x]) * 0.5;

                for (int y = 1; y < ys.length; y++) {
                    double centreY = (ys[y - 1] + ys[y]) * 0.5;

                    for (int z = 1; z < zs.length; z++) {
                        double centreZ = (zs[z - 1] + zs[z]) * 0.5;
                        int filled = 0;

                        for (AABB box : boxes) {
                            if (centreX > box.minX && centreX < box.maxX && centreY > box.minY && centreY < box.maxY && centreZ > box.minZ && centreZ < box.maxZ) {
                                filled = 1;
                                break;
                            }
                        }

                        this.sums[this.index(x, y, z)] = filled + this.sums[this.index(x - 1, y, z)] + this.sums[this.index(x, y - 1, z)] + this.sums[this.index(x, y, z - 1)] - this.sums[this.index(x - 1, y - 1, z)] - this.sums[this.index(x - 1, y, z - 1)] - this.sums[this.index(x, y - 1, z - 1)] + this.sums[this.index(x - 1, y - 1, z - 1)];
                    }
                }
            }
        }

        private int index(int x, int y, int z) {
            return (x * this.sizeY + y) * this.sizeZ + z;
        }

        private boolean isFull(int x0, int x1, int y0, int y1, int z0, int z1) {
            int count = this.sums[this.index(x1, y1, z1)] - this.sums[this.index(x0, y1, z1)] - this.sums[this.index(x1, y0, z1)] - this.sums[this.index(x1, y1, z0)] + this.sums[this.index(x0, y0, z1)] + this.sums[this.index(x0, y1, z0)] + this.sums[this.index(x1, y0, z0)] - this.sums[this.index(x0, y0, z0)];
            return count == (x1 - x0) * (y1 - y0) * (z1 - z0);
        }

        private boolean canGrow(int x0, int x1, int y0, int y1, int z0, int z1) {
            if (x0 > 0 && this.isFull(x0 - 1, x0, y0, y1, z0, z1)) return true;
            if (x1 < this.lastX && this.isFull(x1, x1 + 1, y0, y1, z0, z1)) return true;
            if (y0 > 0 && this.isFull(x0, x1, y0 - 1, y0, z0, z1)) return true;
            if (y1 < this.lastY && this.isFull(x0, x1, y1, y1 + 1, z0, z1)) return true;
            if (z0 > 0 && this.isFull(x0, x1, y0, y1, z0 - 1, z0)) return true;
            return z1 < this.lastZ && this.isFull(x0, x1, y0, y1, z1, z1 + 1);
        }
    }
}
