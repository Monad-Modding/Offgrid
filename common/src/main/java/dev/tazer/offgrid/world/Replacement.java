package dev.tazer.offgrid.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

public record Replacement(boolean host, List<Overlay> overlays) {

    public static Replacement all(Level level, BlockPos pos) {
        return new Replacement(true, OffgridLevel.of(level).getOverlays(pos));
    }

    public static Replacement matching(Level level, BlockPos pos, Predicate<BlockInWorld> filter, boolean host) {
        List<Overlay> overlays = new ArrayList<>();

        for (Overlay overlay : OffgridLevel.of(level).getOverlays(pos)) {
            if (OverlayContext.call(level, pos, overlay, () -> filter.test(new BlockInWorld(level, pos, true)))) {
                overlays.add(overlay);
            }
        }

        return new Replacement(host, overlays);
    }

    public boolean onOverlays(Level level, BlockPos pos, Supplier<Boolean> action) {
        boolean changed = false;

        for (Overlay overlay : this.overlays) {
            changed |= OverlayContext.call(level, pos, overlay, action);
        }

        return changed;
    }

    public boolean place(ServerLevel level, BlockPos pos, BlockState state, Supplier<Boolean> placing) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        boolean changed = false;

        for (Overlay overlay : this.overlays) {
            boolean there = offgrid.contains(pos, overlay);

            if (this.host || state.isAir()) {
                if (overlay.getBlockEntity() instanceof Clearable contents) {
                    contents.clearContent();
                }

                Overlays.remove(level, pos, overlay, false);
                changed |= there;
            } else if (!this.fits(level, new Occupant(pos, state, overlay.getOffset(), overlay))) {
                continue;
            } else if (there) {
                changed |= OverlayContext.call(level, pos, overlay, placing);
            } else {
                changed |= Overlays.add(level, pos, state, overlay.getOffset(), null) != null;
            }
        }

        return this.host ? placing.get() || changed : changed;
    }

    private boolean fits(Level level, Occupant placed) {
        if (!Overlays.canShare(placed.state()) && Blocklogging.at(level, placed.pos(), placed.state(), placed.offset()) == null) return false;
        return Overlays.holds(level, placed) && !Overlays.obstructed(level, placed);
    }
}
