package dev.tazer.offgrid.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

public class Connections {

    private static final String NONE = "none";

    public static boolean isConnector(BlockState state) {
        return Detection.joins(state) && !(state.getBlock() instanceof ChainBlock);
    }

    @Nullable
    public static BlockState loggedAt(BlockGetter getter, BlockPos pos, boolean connector) {
        OffgridLevel offgrid = OffgridLevel.find(getter);
        if (offgrid == null || offgrid.isEmpty()) return null;
        Cell cell = offgrid.getCell(pos);
        if (cell == null || !cell.hasOverlays()) return null;

        for (Overlay overlay : cell.overlays()) {
            BlockState state = overlay.getState();
            if (Blocklogging.canBlocklog(state) && isConnector(state) == connector && Blocklogging.at(getter, pos, state, overlay.getOffset()) != null) return state;
        }

        return null;
    }

    private static boolean isLogged(BlockGetter getter, BlockPos pos) {
        return loggedAt(getter, pos, true) != null || loggedAt(getter, pos, false) != null;
    }

    private static boolean looksAround(BlockState state) {
        return isConnector(state) || Blocklogging.canBlocklog(state);
    }

    @Nullable
    private static BlockState seenBy(BlockState asking, BlockGetter getter, BlockPos pos, BlockPos neighbour) {
        if (!looksAround(asking)) return null;
        boolean connector = isConnector(asking);
        if (connector && isMoved(getter, neighbour)) return Blocks.AIR.defaultBlockState();
        return pos.distManhattan(neighbour) == 1 ? loggedAt(getter, neighbour, connector) : null;
    }

    public static BlockState forShape(BlockState asking, BlockGetter getter, BlockPos pos, BlockPos neighbour, BlockState neighbourState) {
        BlockState seen = seenBy(asking, getter, pos, neighbour);
        return seen == null ? neighbourState : seen;
    }

    public static BlockState look(BlockState state, BlockGetter getter, BlockPos pos, Supplier<BlockState> action) {
        OffgridLevel offgrid = OffgridLevel.find(getter);
        if (offgrid == null || offgrid.isEmpty() || !looksAround(state)) return action.get();
        return Scope.with(Scope.VIEWER, new Viewer(getter, state, pos), action);
    }

    @Nullable
    public static BlockState viewedAt(BlockGetter getter, BlockPos pos) {
        Viewer viewer = Scope.get(Scope.VIEWER);
        return viewer == null || viewer.level() != getter || viewer.pos().equals(pos) ? null : seenBy(viewer.state(), getter, viewer.pos(), pos);
    }

    private static boolean isMoved(BlockGetter getter, BlockPos pos) {
        Placement.Plan plan = Placement.active();
        if (plan != null && plan.getKind() == Placement.PlanKind.OFFSET && plan.getLevel() == getter && plan.getCell().equals(pos)) return !Overlays.isZero(plan.getOffset());
        return Offsets.at(getter, pos) != null;
    }

    public static BlockState forCulling(BlockState asking, BlockGetter getter, BlockPos neighbour, BlockState neighbourState) {
        if (Offsets.at(getter, neighbour) != null) return Blocks.AIR.defaultBlockState();
        if (!isConnector(asking)) return neighbourState;
        BlockState logged = loggedAt(getter, neighbour, true);
        return logged != null ? logged : neighbourState;
    }

    public static void update(ServerLevel level, BlockPos pos) {
        Scope scope = Scope.current();
        enqueueAround(pos);

        if (scope.isSettling()) return;
        scope.setSettling(true);

        try {
            int budget = 256;
            while (!scope.getSettleQueue().isEmpty() && budget-- > 0) {
                BlockPos next = scope.getSettleQueue().poll();
                scope.getSettleQueued().remove(next.asLong());
                OverlayContext.runOutside(() -> settle(level, next));
            }
        } finally {
            scope.setSettling(false);
            scope.getSettleQueue().clear();
            scope.getSettleQueued().clear();
        }
    }

    public static boolean involves(BlockGetter getter, BlockPos pos) {
        if (isLogged(getter, pos)) return true;

        boolean joins = isConnector(getter.getBlockState(pos));

        for (Direction direction : Direction.values()) {
            BlockPos neighbour = pos.relative(direction);
            if (isLogged(getter, neighbour) || joins && Offsets.at(getter, neighbour) != null) return true;
        }

        return false;
    }

    public static BlockState straight(BlockState state) {
        BlockState straight = state;

        for (String diagonal : List.of("north_east", "south_east", "south_west", "north_west")) {
            Property<?> property = Detection.property(state, diagonal);
            if (property != null) {
                straight = withoutSide(straight, property);
            }
        }

        return straight;
    }

    private static void enqueueAround(BlockPos pos) {
        enqueue(pos);

        for (Direction direction : Direction.values()) {
            enqueue(pos.relative(direction));
        }
    }

    private static void enqueue(BlockPos pos) {
        Scope scope = Scope.current();
        if (scope.getSettleQueued().add(pos.asLong())) {
            scope.getSettleQueue().add(pos.immutable());
        }
    }

    private static void settle(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return;
        BlockState host = Blocklogging.hostState(level, pos);

        OffgridLevel offgrid = OffgridLevel.of(level);
        for (Overlay overlay : List.copyOf(offgrid.getOverlays(pos))) {
            BlockState current = overlay.getState();
            if (!Blocklogging.canBlocklog(current) || Blocklogging.at(level, pos, overlay) == null) {
                continue;
            }

            BlockState natural = straight(OverlayContext.call(level, pos, overlay, () -> Block.updateFromNeighbourShapes(current, level, pos)));
            if (Blocklogging.of(natural, host, overlay.getOffset()) == null) {
                Overlays.destroy(level, pos, overlay);
                enqueueAround(pos);
                continue;
            }

            if (natural != current && Overlays.applyState(level, pos, overlay, natural, Block.UPDATE_CLIENTS)) {
                enqueueAround(pos);
            }
        }

        BlockState real = offgrid.getRealState(pos);
        if (!looksAround(real)) return;
        BlockState natural = Block.updateFromNeighbourShapes(real, level, pos);
        if (natural != real && !natural.isAir()) {
            level.setBlock(pos, natural, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            enqueueAround(pos);
        }
    }

    private static <T extends Comparable<T>> BlockState withoutSide(BlockState state, Property<T> property) {
        for (T value : property.getPossibleValues()) {
            if (value instanceof Boolean connected ? !connected : NONE.equals(property.getName(value))) return state.setValue(property, value);
        }

        return state;
    }

    public record Viewer(BlockGetter level, BlockState state, BlockPos pos) {
    }
}
