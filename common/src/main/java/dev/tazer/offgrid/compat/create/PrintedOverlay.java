//? if <26 {
package dev.tazer.offgrid.compat.create;

import dev.tazer.offgrid.OffgridTags;
import dev.tazer.offgrid.world.Cell;
import dev.tazer.offgrid.world.Occupant;
import dev.tazer.offgrid.world.OffgridLevel;
import dev.tazer.offgrid.world.OffgridChunk;
import dev.tazer.offgrid.world.Overlay;
import dev.tazer.offgrid.world.Overlays;
import dev.tazer.offgrid.world.Pieces;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public record PrintedOverlay(BlockPos pos, BlockState state, Vec3 offset, @Nullable CompoundTag tag) {

    public static List<PrintedOverlay> collect(BlockGetter schematic) {
        OffgridLevel offgrid = OffgridLevel.find(schematic);
        if (offgrid == null || offgrid.isEmpty()) return List.of();
        List<PrintedOverlay> overlays = new ArrayList<>();

        for (Long2ObjectMap.Entry<OffgridChunk> chunk : offgrid.getChunks().long2ObjectEntrySet()) {
            for (Long2ObjectMap.Entry<Cell> cell : chunk.getValue().getCells().long2ObjectEntrySet()) {
                BlockPos pos = BlockPos.of(cell.getLongKey());

                for (Overlay overlay : cell.getValue().overlays()) {
                    overlays.add(new PrintedOverlay(pos, overlay.getState(), overlay.getOffset(), overlay.getBlockEntityTag()));
                }
            }
        }

        overlays.sort(Comparator.comparingInt((PrintedOverlay overlay) -> overlay.pos().getY()).thenComparingInt(overlay -> overlay.pos().getZ()).thenComparingInt(overlay -> overlay.pos().getX()));

        return List.copyOf(overlays);
    }

    @Nullable
    public static Vec3 offsetAt(@Nullable BlockGetter schematic, BlockPos pos) {
        Cell cell = OffgridLevel.findCell(schematic, pos);
        return cell == null || cell.offset() == null || Overlays.isZero(cell.offset()) ? null : cell.offset();
    }

    public static void printOffset(ServerLevel level, BlockPos pos, BlockState printed, Vec3 offset) {
        if (!level.isLoaded(pos)) return;
        BlockState placed = level.getBlockState(pos);
        if (!placed.is(printed.getBlock())) return;
        if (placed.is(OffgridTags.NEVER_OFFGRID)) return;
        Occupant block = Occupant.real(pos, placed, offset);
        if (!Overlays.holds(level, block)) return;
        OffgridLevel.of(level).update(pos, cell -> cell.withOffset(offset));
        Occupant other = Pieces.placedOther(level, block);

        if (other != null) {
            OffgridLevel.of(level).update(other.pos(), cell -> cell.withOffset(offset));
        }
    }

    public boolean isPlaced(Level level) {
        for (Overlay existing : OffgridLevel.of(level).getOverlays(this.pos)) {
            if (existing.isSamePlacement(this.state, this.offset)) return true;
        }

        return false;
    }

    public boolean isPrintable(Level level) {
        if (!level.isLoaded(this.pos) || this.isPlaced(level)) return false;
        return Overlays.holds(level, Occupant.planned(this.pos, this.state, this.offset)) && !Overlays.obstructed(level, Occupant.planned(this.pos, this.state, this.offset));
    }
}
//?}
