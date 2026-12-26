package dev.tazer.offgrid.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class Pieces {

    public static boolean isFixed(BlockState state) {
        return state.hasProperty(BlockStateProperties.HALF) || Detection.isPart(state) && !Detection.isRooted(state);
    }

    @Nullable
    public static Occupant other(Occupant block) {
        BlockState state = block.state();
        if (!Detection.isPart(state)) return null;

        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            boolean lower = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
            return Occupant.real(lower ? block.pos().above() : block.pos().below(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, lower ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER), block.offset());
        }

        if (state.hasProperty(BlockStateProperties.BED_PART) && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            boolean foot = state.getValue(BlockStateProperties.BED_PART) == BedPart.FOOT;
            Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            return Occupant.real(block.pos().relative(foot ? facing : facing.getOpposite()), state.setValue(BlockStateProperties.BED_PART, foot ? BedPart.HEAD : BedPart.FOOT), block.offset());
        }

        return null;
    }

    @Nullable
    public static Occupant placedOther(Level level, Occupant block) {
        Occupant other = block.isReal() ? other(block) : null;
        if (other == null || !level.hasChunkAt(other.pos())) return null;
        BlockState state = OffgridLevel.of(level).getRealState(other.pos());
        return state.is(block.state().getBlock()) ? Occupant.real(other.pos(), state, other.offset()) : null;
    }

    public static boolean lostOther(Level level, Occupant block, BlockPos changed) {
        Occupant other = other(block);
        return other != null && other.pos().equals(changed) && placedOther(level, block) == null;
    }

    public static Occupant first(Level level, Occupant block) {
        BlockState state = block.state();
        if (isColumn(state)) return root(level, block);
        boolean second = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER || state.hasProperty(BlockStateProperties.BED_PART) && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD;
        Occupant other = second ? placedOther(level, block) : null;
        return other == null ? block : other;
    }

    public static List<Occupant> restOfColumn(Level level, Occupant root) {
        List<Occupant> pieces = new ArrayList<>();
        if (!isColumn(root.state())) return pieces;
        Direction support = Support.direction(root.state());
        OffgridLevel offgrid = OffgridLevel.of(level);
        BlockPos pos = root.pos().relative(support.getOpposite());

        while (level.hasChunkAt(pos) && isPiece(offgrid.getRealState(pos), support)) {
            Vec3 offset = Offsets.at(level, pos);
            pieces.add(Occupant.real(pos, offgrid.getRealState(pos), offset == null ? Vec3.ZERO : offset));
            pos = pos.relative(support.getOpposite());
        }

        return pieces;
    }

    public static boolean extendsColumn(Level level, BlockPos pos, BlockState state) {
        if (!isColumn(state)) return false;
        Direction support = Support.direction(state);
        BlockPos next = pos.relative(support);

        return level.hasChunkAt(next) && isPiece(OffgridLevel.of(level).getRealState(next), support);
    }

    private static Occupant root(Level level, Occupant block) {
        Direction support = Support.direction(block.state());
        OffgridLevel offgrid = OffgridLevel.of(level);
        BlockPos pos = block.pos();

        while (level.hasChunkAt(pos.relative(support)) && isPiece(offgrid.getRealState(pos.relative(support)), support)) {
            pos = pos.relative(support);
        }

        if (pos.equals(block.pos())) return block;
        Vec3 offset = Offsets.at(level, pos);

        return Occupant.real(pos, offgrid.getRealState(pos), offset == null ? Vec3.ZERO : offset);
    }

    private static boolean isColumn(BlockState state) {
        return Detection.isRooted(state) && !Detection.isPart(state) && Support.direction(state).getAxis() == Direction.Axis.Y;
    }

    private static boolean isPiece(BlockState state, Direction support) {
        return isColumn(state) && Support.direction(state) == support;
    }

    public static boolean fits(Level level, Occupant block, @Nullable Occupant self, boolean sitters) {
        if (Overlays.collides(level, block, self, sitters)) return false;
        Occupant other = other(block);
        if (other == null) return true;
        if (Overlays.collides(level, other, self == null ? null : other, sitters)) return false;
        if (other.pos().getY() != block.pos().getY() || Overlays.isZero(block.offset())) return true;
        Support.Contact contact = Support.contact(level, other, Direction.DOWN);
        return contact == null || Surfaces.surfaceAt(level, contact.cell(), self == null ? null : other).support().isEmpty() || Surfaces.supports(level, contact.location(), Direction.UP);
    }
}
