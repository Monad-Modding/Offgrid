package dev.tazer.offgrid.world;

import dev.tazer.offgrid.OffgridTags;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public record Occupant(BlockPos pos, BlockState state, Vec3 offset, @Nullable Overlay overlay) {

    public static Occupant real(BlockPos pos, BlockState state, Vec3 offset) {
        return new Occupant(pos, state, offset, null);
    }

    public static Occupant of(BlockPos pos, Overlay overlay) {
        return new Occupant(pos, overlay.getState(), overlay.getOffset(), overlay);
    }

    public static Occupant planned(BlockPos pos, BlockState state, Vec3 offset) {
        return of(pos, new Overlay(-1, state, offset, null));
    }

    public static List<Occupant> in(Level level, BlockPos cell) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        List<Occupant> occupants = new ArrayList<>();

        for (BlockPos cursor : BlockPos.betweenClosed(cell.offset(-1, -1, -1), cell.offset(1, 1, 1))) {
            boolean own = cursor.equals(cell);
            Cell data = offgrid.getCell(cursor);
            if (!own && data == null || !level.hasChunkAt(cursor)) {
                continue;
            }

            BlockPos pos = cursor.immutable();
            BlockState state = offgrid.getRealState(pos);
            boolean moved = data != null && data.offset() != null;
            if (!state.isAir() && (own || moved)) {
                add(level, cell, occupants, real(pos, state, moved ? data.offset() : Vec3.ZERO));
            }

            if (data == null) {
                continue;
            }

            for (Overlay overlay : data.overlays()) {
                if (own || !Overlays.isZero(overlay.getOffset())) {
                    add(level, cell, occupants, of(pos, overlay));
                }
            }
        }

        return occupants;
    }

    private static void add(Level level, BlockPos cell, List<Occupant> occupants, Occupant occupant) {
        if (Overlays.isZero(occupant.offset()) || occupant.reaches(level, cell)) {
            occupants.add(occupant);
        }
    }

    public boolean isReal() {
        return this.overlay == null;
    }

    public boolean isSame(@Nullable Occupant other) {
        return other != null && this.overlay == other.overlay && this.pos.equals(other.pos);
    }

    public Occupant at(Vec3 offset) {
        return new Occupant(this.pos, this.state, offset, this.overlay);
    }

    public Occupant closed() {
        return new Occupant(this.pos, Support.closed(this.state), this.offset, this.overlay);
    }

    public VoxelShape outline(Level level) {
        return Detection.isRooted(this.state) ? OverlayShapes.of(this.state, this.offset) : this.shifted(level);
    }

    public VoxelShape shifted(Level level) {
        if (this.isReal() && Overlays.isZero(this.offset) && !this.state.is(OffgridTags.HANGS_FROM_CEILING)) return this.state.getShape(level, this.pos, CollisionContext.empty());
        return OverlayShapes.of(level, this.pos, this.state, this.offset, this.overlay);
    }

    public VoxelShape outline(Level level, BlockPos cell) {
        return this.from(cell, this.outline(level));
    }

    public VoxelShape shifted(Level level, BlockPos cell) {
        return this.from(cell, this.shifted(level));
    }

    public VoxelShape filled(Level level) {
        return this.inOwnSpace(this.outline(level));
    }

    public VoxelShape filled(Level level, BlockPos cell) {
        return this.from(cell, this.filled(level));
    }

    public VoxelShape inOwnSpace(VoxelShape outline) {
        return Shapes.join(outline, Shapes.block().move(this.offset.x, this.offset.y, this.offset.z), BooleanOp.AND);
    }

    public VoxelShape support(Level level, BlockPos cell) {
        if (this.overlay != null) return this.from(cell, OverlayShapes.support(level, this.pos, this.overlay));
        if (this.state.canBeReplaced()) return Shapes.empty();
        if (Overlays.isZero(this.offset)) return this.from(cell, this.state.getBlockSupportShape(level, this.pos));
        return this.from(cell, OverlayShapes.support(level, this.pos, new Overlay(-1, this.state, this.offset, null)));
    }

    public boolean outranks(Occupant other) {
        BlockState mine = this.state.getBlock().defaultBlockState();
        BlockState theirs = other.state.getBlock().defaultBlockState();
        if (Overlays.canOverlay(mine) != Overlays.canOverlay(theirs)) return !Overlays.canOverlay(mine);
        if (Overlays.canShare(mine) != Overlays.canShare(theirs)) return !Overlays.canShare(mine);
        if (mine.hasBlockEntity() != theirs.hasBlockEntity()) return mine.hasBlockEntity();
        if (mine.isSignalSource() != theirs.isSignalSource()) return mine.isSignalSource();
        if (collides(mine) != collides(theirs)) return collides(mine);
        double distance = this.offset.lengthSqr() - other.offset.lengthSqr();
        if (Math.abs(distance) > Support.EPSILON) return distance < 0;
        if (Math.abs(this.offset.z - other.offset.z) > Support.EPSILON) return this.offset.z < other.offset.z;
        return this.offset.x > other.offset.x;
    }

    private static boolean collides(BlockState state) {
        return !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty()).isEmpty();
    }

    private VoxelShape from(BlockPos cell, VoxelShape shape) {
        if (shape.isEmpty() || this.pos.equals(cell)) return shape;
        return shape.move(this.pos.getX() - cell.getX(), this.pos.getY() - cell.getY(), this.pos.getZ() - cell.getZ());
    }

    private boolean reaches(Level level, BlockPos cell) {
        VoxelShape shape = this.outline(level, cell);
        if (shape.isEmpty()) return false;
        AABB bounds = shape.bounds().deflate(Support.EPSILON);
        return bounds.maxX > 0 && bounds.minX < 1 && bounds.maxY > 0 && bounds.minY < 1 && bounds.maxZ > 0 && bounds.minZ < 1;
    }
}
