package dev.tazer.offgrid.slab;

import dev.tazer.offgrid.registry.OffgridBlocks;
import dev.tazer.offgrid.world.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChangeOverTimeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;

public class MixedSlabs {

    private static final VoxelShape[][] HALF_SHAPES = {
            {Shapes.box(0, 0, 0, 0.5, 1, 1), Shapes.box(0.5, 0, 0, 1, 1, 1)},
            {Shapes.box(0, 0, 0, 1, 0.5, 1), Shapes.box(0, 0.5, 0, 1, 1, 1)},
            {Shapes.box(0, 0, 0, 1, 1, 0.5), Shapes.box(0, 0, 0.5, 1, 1, 1)}};
    private static final List<SlabFamily> FAMILIES = new ArrayList<>(List.of(new HorizontalSlabs()));
    private static final List<UnaryOperator<Block>> PARENTS = new ArrayList<>();

    public static void addFamily(SlabFamily family) {
        FAMILIES.add(family);
    }

    public static void addParent(UnaryOperator<Block> parent) {
        PARENTS.add(parent);
    }

    public static Block parentOf(Block block) {
        Block parent = block;

        for (UnaryOperator<Block> resolver : PARENTS) {
            parent = resolver.apply(parent);
        }

        return parent;
    }

    private static boolean sameMaterial(Block first, Block second) {
        return first == second || parentOf(first) == parentOf(second);
    }

    @Nullable
    private static SlabFamily familyOf(BlockState state) {
        for (SlabFamily family : FAMILIES) {
            if (family.isSingle(state)) return family;
        }

        return null;
    }

    public static boolean canMergeInto(BlockState existing, BlockPlaceContext context) {
        SlabFamily family = familyOf(existing);
        if (family == null || !(context.getItemInHand().getItem() instanceof BlockItem item)) return false;
        Block held = item.getBlock();
        if (sameMaterial(held, existing.getBlock()) || !family.isMember(held)) return false;
        return family.entersEmptyHalf(existing, context);
    }

    @Nullable
    private static SlabFamily.Halves halves(BlockState existing, BlockState placing) {
        if (sameMaterial(placing.getBlock(), existing.getBlock())) return null;
        SlabFamily family = familyOf(existing);
        return family == null ? null : family.combine(existing, placing);
    }

    public static boolean mixes(BlockPlaceContext context, BlockState placing) {
        return halves(context.getLevel().getBlockState(context.getClickedPos()), placing) != null;
    }

    public static boolean placeHalf(BlockPlaceContext context, BlockState placing) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState existing = level.getBlockState(pos);
        SlabFamily.Halves halves = halves(existing, placing);
        if (halves == null) return false;
        CompoundTag kept = existing.hasBlockEntity() ? BlockEntities.saveAt(level, pos) : null;

        if (!level.setBlock(pos, mixedState(halves.axis(), halves.first(), halves.second()), Block.UPDATE_ALL_IMMEDIATE)) return false;

        if (level.getBlockEntity(pos) instanceof MixedSlabBlockEntity entity) {
            boolean placedSecond = halves.first().equals(dry(existing));
            entity.setHalves(halves.first(), halves.second());
            entity.setHalfEntityTag(!placedSecond, kept);
            BlockEntity created = entity.getHalfEntity(placedSecond);
            if (created != null) {
                initialise(context, pos, placedSecond ? halves.second() : halves.first(), created);
                entity.setChanged();
                level.sendBlockUpdated(pos, level.getBlockState(pos), level.getBlockState(pos), Block.UPDATE_ALL_IMMEDIATE);
            }
        }

        AtomicReference<BlockState> placed = Scope.get(Scope.PLACED_HALF);
        if (placed != null) {
            placed.set(placing);
        }

        return true;
    }

    private static void initialise(BlockPlaceContext context, BlockPos pos, BlockState half, BlockEntity created) {
        Level level = context.getLevel();
        ItemStack stack = context.getItemInHand();
        viewingHalf(level, pos, half, created, () -> {
            BlockItem.updateCustomBlockEntityTag(level, context.getPlayer(), pos, stack);
            //? if >=1.20.5 {
            created.applyComponentsFromItemStack(stack);
            //?}
            half.getBlock().setPlacedBy(level, pos, half, context.getPlayer(), stack);
        });
    }

    public static void viewingHalf(BlockGetter level, BlockPos pos, BlockState half, @Nullable BlockEntity blockEntity, Runnable action) {
        BlockEntities.viewing(blockEntity, () -> Scope.run(Scope.VIEWED_HALF, new HalfView(pos.immutable(), half), action));
    }

    @Nullable
    public static BlockState viewedHalf(BlockPos pos) {
        HalfView view = Scope.get(Scope.VIEWED_HALF);
        return view != null && view.pos().equals(pos) ? view.state() : null;
    }

    @Nullable
    public static BlockEntity halfEntity(BlockGetter level, BlockPos pos, boolean second) {
        MixedSlabBlockEntity entity = entity(level, pos);
        return entity == null ? null : entity.getHalfEntity(second);
    }

    @Nullable
    public static BlockState placedHalf() {
        AtomicReference<BlockState> placed = Scope.get(Scope.PLACED_HALF);
        return placed == null ? null : placed.get();
    }

    public static boolean mergesInto(Level level, BlockPos from, BlockState moving, BlockPos to, BlockState fixed, Direction direction) {
        if (merge(moving, fixed, direction) == null) return false;
        return !OffgridLevel.hasCell(level, from.getX(), from.getY(), from.getZ()) && !OffgridLevel.hasCell(level, to.getX(), to.getY(), to.getZ());
    }

    @Nullable
    public static Merge merge(BlockState moving, BlockState fixed, Direction direction) {
        SlabFamily family = familyOf(fixed);
        if (family == null) return null;
        if (!family.isSingle(moving)) return null;
        if (moving.hasBlockEntity()) return null;
        if (fixed.hasBlockEntity()) return null;
        Direction side = family.side(moving);
        if (side != family.side(fixed).getOpposite() || side == direction) return null;
        SlabFamily.Halves halves = family.combine(fixed, moving);
        if (halves == null) return null;
        BlockState state = moving.getBlock() == fixed.getBlock() ? family.doubled(fixed) : mixedState(halves.axis(), halves.first(), halves.second());
        MovingBlockData.Stationary stationary = family.side(fixed).getAxisDirection() == Direction.AxisDirection.POSITIVE ? MovingBlockData.Stationary.SECOND : MovingBlockData.Stationary.FIRST;
        return new Merge(state, halves.first(), halves.second(), stationary);
    }

    public static BlockState mixedState(Direction.Axis axis, @Nullable BlockState first, @Nullable BlockState second) {
        BlockState state = OffgridBlocks.getMixedSlab().defaultBlockState().setValue(MixedSlabBlock.AXIS, axis);
        if (first == null || second == null) return state;
        int light = Math.min(15, Math.max(first.getLightEmission(), second.getLightEmission()));
        boolean opaque = first.canOcclude() && second.canOcclude();
        return state.setValue(MixedSlabBlock.LIGHT, light).setValue(MixedSlabBlock.OPAQUE, opaque).setValue(MixedSlabBlock.WEATHERING, isAging(first) || isAging(second));
    }

    public static boolean isAging(BlockState half) {
        return half.getBlock() instanceof ChangeOverTimeBlock<?> aging && aging.getNext(half).isPresent();
    }

    @Nullable
    public static MixedSlabBlockEntity entity(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof MixedSlabBlockEntity entity && entity.isComplete() ? entity : null;
    }

    @Nullable
    public static BlockState half(BlockGetter level, BlockPos pos, boolean second) {
        MixedSlabBlockEntity entity = entity(level, pos);
        return entity == null ? null : entity.getHalf(second);
    }

    public static void replaceHalf(Level level, BlockPos pos, boolean second, BlockState half) {
        MixedSlabBlockEntity entity = entity(level, pos);
        if (entity == null) return;
        replaceHalves(level, pos, entity, second ? entity.getFirst() : half, second ? half : entity.getSecond());
    }

    public static void replaceHalves(Level level, BlockPos pos, MixedSlabBlockEntity entity, BlockState first, BlockState second) {
        BlockState current = level.getBlockState(pos);
        if (current.getBlock() instanceof MixedSlabBlock) {
            BlockState updated = mixedState(current.getValue(MixedSlabBlock.AXIS), first, second);
            entity.setHalves(first, second);

            if (updated != current) {
                level.setBlock(pos, updated, Block.UPDATE_ALL);
            }
        }
    }

    public static boolean keepsShape(BlockState candidate, BlockState original) {
        if (candidate.hasBlockEntity()) return false;

        for (SlabFamily family : FAMILIES) {
            if (family.isSingle(original)) return family.keepsShape(candidate, original);
        }

        return false;
    }

    public static PushReaction pushReaction(BlockGetter level, BlockPos pos, PushReaction original) {
        MixedSlabBlockEntity entity = entity(level, pos);
        if (entity == null) return original;
        if (isImmovable(entity.getFirst(), level, pos)) return PushReaction.BLOCK;
        if (isImmovable(entity.getSecond(), level, pos)) return PushReaction.BLOCK;
        if (entity.getFirst().hasBlockEntity()) return PushReaction.BLOCK;
        if (entity.getSecond().hasBlockEntity()) return PushReaction.BLOCK;
        return original;
    }

    private static boolean isImmovable(BlockState half, BlockGetter level, BlockPos pos) {
        return half.getPistonPushReaction() == PushReaction.BLOCK || half.getDestroySpeed(level, pos) == -1;
    }

    public static BlockState dry(BlockState state) {
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)) return state.setValue(BlockStateProperties.WATERLOGGED, false);
        return state;
    }

    public static VoxelShape halfShape(Direction.Axis axis, boolean second) {
        return HALF_SHAPES[axis.ordinal()][second ? 1 : 0];
    }

    public static boolean targetsSecond(Entity viewer, BlockPos pos, Direction.Axis axis) {
        MinedHalf mined = Scope.get(Scope.MINED_HALF);
        if (mined != null && mined.pos().equals(pos)) return mined.second();
        Level level = viewer.level();
        Vec3 worldEye = viewer.getEyePosition();
        double reach = viewer instanceof Player player ? Players.reach(player) : 6;
        Vec3 eye = SubLevelSpace.toLocal(level, pos, worldEye);
        Vec3 end = SubLevelSpace.toLocal(level, pos, worldEye.add(viewer.getViewVector(1).scale(reach + 1)));
        Optional<Vec3> hit = new AABB(pos).clip(eye, end);
        Vec3 point = hit.orElse(eye);
        double along = axis.choose(point.x - pos.getX(), point.y - pos.getY(), point.z - pos.getZ());
        if (Math.abs(along - 0.5) < Support.EPSILON) return axis.choose(eye.x - pos.getX(), eye.y - pos.getY(), eye.z - pos.getZ()) > 0.5;
        return along > 0.5;
    }

    public static void turn(LevelAccessor level, BlockPos pos, Direction turned, UnaryOperator<BlockState> states) {
        BlockState state = level.getBlockState(pos);
        MixedSlabBlockEntity entity = entity(level, pos);
        if (entity == null || !entity.isComplete() || !(state.getBlock() instanceof MixedSlabBlock)) return;
        BlockState first = states.apply(entity.getFirst());
        BlockState second = states.apply(entity.getSecond());
        boolean swap = turned.getAxisDirection() == Direction.AxisDirection.NEGATIVE;
        BlockState turnedState = state.setValue(MixedSlabBlock.AXIS, turned.getAxis());
        if (turnedState != state) {
            level.setBlock(pos, turnedState, Block.UPDATE_CLIENTS);
        }

        if (swap) {
            entity.swapHalfEntities();
        }

        entity.setHalves(swap ? second : first, swap ? first : second);
    }

    public static boolean targetsSecond(HitResult target, BlockPos pos, Direction.Axis axis) {
        return targetsSecond(target.getLocation(), pos, axis);
    }

    public static boolean targetsSecond(Vec3 location, BlockPos pos, Direction.Axis axis) {
        return axis.choose(location.x - pos.getX(), location.y - pos.getY(), location.z - pos.getZ()) > 0.5;
    }

    public static boolean containsSecond(Vec3 point, BlockPos pos, Direction.Axis axis) {
        if (axis == Direction.Axis.Y) return true;
        return axis.choose(point.x - pos.getX(), point.y - pos.getY(), point.z - pos.getZ()) > 0.5;
    }

    public record HalfView(BlockPos pos, BlockState state) {
    }

    public record MinedHalf(BlockPos pos, boolean second) {
    }

    public record Merge(BlockState state, BlockState first, BlockState second, MovingBlockData.Stationary stationary) {
    }
}
