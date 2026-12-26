package dev.tazer.offgrid.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.List;

public class Swing {

    private final List<Runnable> effects = new ArrayList<>();
    private final BlockPos pos;

    private boolean stuck;

    private Swing(BlockPos pos) {
        this.pos = pos.immutable();
    }

    public static void run(Level level, BlockPos pos, BlockState state, Runnable action) {
        boolean opens = state.hasProperty(BlockStateProperties.OPEN) && !OffgridLevel.of(level).isEmpty();
        if (!opens && Scope.get(Scope.SWING) == null) {
            action.run();
            return;
        }

        Swing swing = opens ? new Swing(pos) : null;
        Scope.run(Scope.SWING, swing, action);
        if (swing == null || swing.stuck) return;

        Scope.run(Scope.SWING, null, () -> {
            for (Runnable effect : swing.effects) {
                if (!Transaction.defer(effect)) {
                    effect.run();
                }
            }
        });
    }

    public static boolean hold(Runnable effect) {
        Swing swing = Scope.get(Scope.SWING);
        return swing != null && swing.effects.add(effect);
    }

    public static void stick(BlockPos pos) {
        Swing swing = Scope.get(Scope.SWING);
        if (swing != null && swing.pos.equals(pos)) {
            swing.stuck = true;
        }
    }
}
