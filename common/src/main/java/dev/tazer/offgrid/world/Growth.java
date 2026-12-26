package dev.tazer.offgrid.world;

import dev.tazer.offgrid.OffgridSettings;
import dev.tazer.offgrid.platform.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

public class Growth {

    public static boolean covers(BlockState state) {
        return state.is(Blocks.SNOW) || state.getBlock() instanceof BaseFireBlock;
    }

    public static double flatTop(BlockState below) {
        boolean ground = below.canOcclude() && below.isSolid() && !below.hasBlockEntity();
        if (Layers.isLayer(below) || !ground && !Blocklogging.isBlockloggable(below)) return 0;
        VoxelShape shape = below.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
        double top = 0;

        for (AABB box : shape.toAabbs()) {
            top = Math.max(top, box.maxY);
        }

        if (top <= Support.EPSILON || top >= 1 - Support.EPSILON) return 0;

        for (AABB box : shape.toAabbs()) {
            if (box.maxY >= top - Support.EPSILON && box.getXsize() >= 1 - Support.EPSILON && box.getZsize() >= 1 - Support.EPSILON) return top;
        }

        return 0;
    }

    public static void sitDown(ServerLevel level, BlockPos pos, BlockState state) {
        if (Placement.active() != null || Scope.get(Scope.EXACT) || !OffgridSettings.of(level).offsetting()) return;
        BlockPos below = pos.below();

        if (covers(state)) {
            double top = flatTop(OffgridLevel.of(level).getRealState(below));
            if (top > 0) {
                Offsets.set(level, pos, new Vec3(0, top - 1, 0));
            }
        } else if (Detection.isRooted(state) && Support.direction(state).getAxis() == Direction.Axis.Y && Overlays.canOffset(state)) {
            Occupant first = Pieces.first(level, Occupant.real(pos, state, Vec3.ZERO));
            if (!first.pos().equals(pos)) {
                Offsets.set(level, pos, Offsets.at(level, first.pos()));
                return;
            }

            Direction support = Support.direction(state);
            Spot spot = Surfaces.spotFor(level, pos.relative(support), support.getOpposite(), Vec3.atCenterOf(pos).relative(support, 0.5), state, Occupant.real(pos, state, Vec3.ZERO));
            if (spot != null && spot.cell().equals(pos) && !Overlays.isZero(spot.offset())) {
                Offsets.set(level, pos, spot.offset());
            }
        }
    }

    public static void sinkGenerated(WorldGenLevel level, BlockPos pos) {
        double top = flatTop(level.getBlockState(pos.below()));
        if (top == 0) return;

        if (level instanceof ServerLevel serverLevel) {
            Offsets.set(serverLevel, pos, new Vec3(0, top - 1, 0));
            return;
        }

        OffgridChunk data = Services.PLATFORM.getOrCreateGeneratingChunkData(level.getLevel(), level.getChunk(pos));
        data.put(pos.asLong(), Cell.of(new Vec3(0, top - 1, 0), List.of()));
    }
}
