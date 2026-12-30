package dev.tazer.offgrid.world;

import dev.tazer.offgrid.Offgrid;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class Detection {

    private static volatile Map<Block, Detected> detected = new ConcurrentHashMap<>();

    @Nullable
    private static volatile List<BlockState> others;

    public static void forget() {
        detected = new ConcurrentHashMap<>();
    }

    public static boolean isHeld(BlockState state) {
        return of(state).kind() == Kind.HELD;
    }

    public static boolean isRooted(BlockState state) {
        return of(state).kind() == Kind.ROOTED;
    }

    public static boolean joins(BlockState state) {
        return of(state).kind() == Kind.CONNECTOR;
    }

    @Nullable
    public static Direction side(BlockState state) {
        return of(state).sides().get(state);
    }

    public static boolean liesFlat(BlockState state) {
        return of(state).flat().contains(state);
    }

    public static boolean isPart(BlockState state) {
        if (state.hasProperty(BlockStateProperties.BED_PART)) return true;
        if (!state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return false;
        BlockState lower = state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER);

        return !standsOnStone(lower, Direction.UP) || isLoose(lower);
    }

    private static Detected of(BlockState state) {
        Map<Block, Detected> known = detected;
        Detected found = known.get(state.getBlock());
        if (found != null) return found;

        found = detect(state.getBlock());
        known.put(state.getBlock(), found);
        return found;
    }

    private static Detected detect(Block block) {
        BlockState state = block.defaultBlockState();
        if (state.isAir() || block instanceof LiquidBlock || block instanceof BaseFireBlock) return Detected.NONE;

        try {
            VoxelShape shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
            if (shape.isEmpty()) return Detected.NONE;
            if (isConnector(state, shape.bounds())) return new Detected(Kind.CONNECTOR, Map.of());
            Map<BlockState, Direction> sides = new HashMap<>();
            if (findColumn(block, sides)) return new Detected(Kind.ROOTED, sides);
            boolean held = findSides(block, sides);
            if (held && !isFull(shape.bounds()) && !isUnsupported(state)) return new Detected(Kind.HELD, sides, findFlat(sides));
            if (held || !isPlant(state)) return new Detected(Kind.NONE, sides);
            List<BlockState> soils = findSoils(state);
            if (!state.hasOffsetFunction() && !isGround(soils)) return new Detected(Kind.NONE, sides);

            for (BlockState possible : block.getStateDefinition().getPossibleStates()) {
                boolean below = growsOn(possible, Direction.DOWN, soils);
                if (below != growsOn(possible, Direction.UP, soils)) {
                    sides.put(possible, below ? Direction.DOWN : Direction.UP);
                }
            }

            return new Detected(sides.containsKey(state) ? Kind.ROOTED : Kind.NONE, sides);
        } catch (RuntimeException e) {
            Offgrid.LOGGER.debug("{} could not say what holds it", state, e);
            return Detected.NONE;
        }
    }

    private static boolean isConnector(BlockState state, AABB bounds) {
        Block block = state.getBlock();
        if (block instanceof CrossCollisionBlock || block instanceof WallBlock || block instanceof ChainBlock) return true;
        return joinsSideways(state) && property(state, "down") == null && bounds.getXsize() <= 0.5 && bounds.getZsize() <= 0.5 && bounds.getYsize() >= 1;
    }

    private static boolean joinsSideways(BlockState state) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (property(state, direction.getSerializedName()) == null) return false;
        }

        return true;
    }

    @Nullable
    public static Property<?> property(BlockState state, String name) {
        for (Property<?> property : state.getProperties()) {
            if (property.getName().equals(name)) return property;
        }

        return null;
    }

    private static boolean isFull(AABB bounds) {
        return bounds.getXsize() >= 1 && bounds.getYsize() >= 1 && bounds.getZsize() >= 1;
    }

    private static boolean isPlant(BlockState state) {
        if (ownsWater(state.getBlock()) || stacks(state)) return false;
        return state.getBlock() instanceof BushBlock || state.hasOffsetFunction() && !state.canSurvive(new LonePlace(), LonePlace.CENTRE);
    }

    private static List<BlockState> findSoils(BlockState state) {
        List<BlockState> soils = new ArrayList<>();

        for (Block block : BuiltInRegistries.BLOCK) {
            List<BlockState> soil = List.of(block.defaultBlockState());
            if (growsOn(state, Direction.DOWN, soil) || growsOn(state, Direction.UP, soil)) {
                soils.addAll(soil);
            }
        }

        return soils;
    }

    private static boolean isGround(List<BlockState> soils) {
        boolean full = false;

        for (BlockState soil : soils) {
            VoxelShape shape = soil.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
            if (shape.isEmpty()) return false;
            full |= Block.isShapeFullBlock(shape);
        }

        return full;
    }

    private static boolean growsOn(BlockState state, Direction side, List<BlockState> soils) {
        LonePlace place = new LonePlace();

        for (BlockState soil : soils) {
            place.put(side, soil);

            try {
                if (state.canSurvive(place, LonePlace.CENTRE)) return true;
            } catch (RuntimeException ignored) {
                return false;
            }
        }

        return false;
    }

    private static boolean stacks(BlockState state) {
        LonePlace place = new LonePlace();
        place.put(Direction.DOWN, state);
        if (state.canSurvive(place, LonePlace.CENTRE)) return true;
        place.put(Direction.UP, state);
        return state.canSurvive(place, LonePlace.CENTRE);
    }

    private static boolean isUnsupported(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof BaseRailBlock || block instanceof DiodeBlock) return true;
        return ownsWater(block) || joinsSideways(state);
    }

    private static Set<BlockState> findFlat(Map<BlockState, Direction> sides) {
        Set<BlockState> flat = new HashSet<>();

        for (Map.Entry<BlockState, Direction> entry : sides.entrySet()) {
            BlockState state = entry.getKey();
            VoxelShape shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
            if (shape.toAabbs().size() != 1 || !state.getBlockSupportShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) {
                continue;
            }

            Direction side = entry.getValue();
            Direction.Axis axis = side.getAxis();
            AABB box = shape.bounds();
            boolean against = side.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? box.min(axis) <= Support.EPSILON : box.max(axis) >= 1 - Support.EPSILON;
            if (against && isThin(box, axis)) {
                flat.add(state);
            }
        }

        return flat;
    }

    private static boolean isThin(AABB box, Direction.Axis axis) {
        double thickness = axis.choose(box.getXsize(), box.getYsize(), box.getZsize());

        for (Direction.Axis other : Direction.Axis.values()) {
            if (other != axis && other.choose(box.getXsize(), box.getYsize(), box.getZsize()) <= thickness) return false;
        }

        return true;
    }

    private static boolean findColumn(Block block, Map<BlockState, Direction> sides) {
        if (isPart(block.defaultBlockState())) return false;

        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            if (isLoose(state)) {
                continue;
            }

            for (Direction side : Direction.values()) {
                if (!standsOnItself(state, side) && (side.getAxis().isVertical() || !standsOnStone(state, side))) {
                    continue;
                }

                if (side.getAxis().isHorizontal() || standsOnOthers(state, side)) {
                    sides.clear();
                    return false;
                }

                if (sides.put(state, side) != null) {
                    sides.remove(state);
                }
            }
        }

        return !sides.isEmpty();
    }

    private static boolean standsOnItself(BlockState state, Direction side) {
        LonePlace place = new LonePlace();

        for (BlockState copy : state.getBlock().getStateDefinition().getPossibleStates()) {
            place.put(side, copy);
            if (state.canSurvive(place, LonePlace.CENTRE) && !copy.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, side.getOpposite())) return true;
            if (!place.isRead()) return false;
        }

        return false;
    }

    private static boolean standsOnOthers(BlockState state, Direction side) {
        if (isPicked(state, side, state)) return false;

        for (BlockState other : others()) {
            if (other.is(state.getBlock()) || other.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, side.getOpposite()) || !standsOn(state, side, other)) {
                continue;
            }

            if (isLoose(other) ? !isPicked(state, side, other) : !standsOnItself(other, side)) return true;
        }

        return false;
    }

    private static boolean isPicked(BlockState state, Direction side, BlockState soil) {
        VoxelShape shape = soil.getBlockSupportShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);

        for (BlockState other : others()) {
            if (other.is(soil.getBlock()) || other.is(state.getBlock()) || other.isSolid() != soil.isSolid() || !isLoose(other)) {
                continue;
            }

            if (!Shapes.joinIsNotEmpty(shape, other.getBlockSupportShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), BooleanOp.NOT_SAME) && !standsOn(state, side, other)) return true;
        }

        return false;
    }

    public static boolean needsOnlyAFace(BlockState state) {
        return standsOnStone(state, Support.direction(state));
    }

    private static boolean standsOnStone(BlockState state, Direction side) {
        try {
            return standsOn(state, side, Blocks.STONE.defaultBlockState());
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public static boolean standsOn(BlockState state, Direction side, BlockState other) {
        LonePlace place = new LonePlace();
        place.put(side, other);

        return state.canSurvive(place, LonePlace.CENTRE);
    }

    private static boolean isLoose(BlockState state) {
        try {
            return state.canSurvive(new LonePlace(), LonePlace.CENTRE);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static List<BlockState> others() {
        List<BlockState> found = others;
        if (found != null) return found;
        found = new ArrayList<>();

        for (Block block : BuiltInRegistries.BLOCK) {
            BlockState state = block.defaultBlockState();
            if (!state.isAir() && state.getFluidState().isEmpty()) {
                found.add(state);
            }
        }

        others = found;
        return found;
    }

    private static boolean ownsWater(Block block) {
        return block instanceof LiquidBlockContainer && !(block instanceof SimpleWaterloggedBlock);
    }

    private static boolean findSides(Block block, Map<BlockState, Direction> sides) {
        LonePlace place = new LonePlace();
        boolean held = false;

        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            place.put(null);
            if (state.canSurvive(place, LonePlace.CENTRE)) {
                continue;
            }

            Direction only = null;
            int count = 0;

            for (Direction direction : Direction.values()) {
                place.put(direction);
                if (state.canSurvive(place, LonePlace.CENTRE)) {
                    only = direction;
                    count++;
                }
            }

            held |= count > 0;

            if (count == 1) {
                sides.put(state, only);
            }
        }

        return held;
    }

    public enum Kind {
        NONE,
        HELD,
        ROOTED,
        CONNECTOR
    }

    public record Detected(Kind kind, Map<BlockState, Direction> sides, Set<BlockState> flat) {

        private static final Detected NONE = new Detected(Kind.NONE, Map.of());

        public Detected(Kind kind, Map<BlockState, Direction> sides) {
            this(kind, sides, Set.of());
        }
    }
}
