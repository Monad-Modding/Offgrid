package dev.tazer.offgrid.world;

import dev.tazer.offgrid.OffgridSettings;
import dev.tazer.offgrid.OffgridTags;
import dev.tazer.offgrid.compat.portals.ImmersivePortals;
import dev.tazer.offgrid.mixin.access.FireBlockAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.OptionalLong;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class Overlays {

    private static final double SLIVER = 1.0 / 16.0 - Support.EPSILON;

    public static boolean canOffset(BlockState state) {
        if (state.is(OffgridTags.NEVER_OFFGRID)) return false;
        if (Blocklogging.canBlocklog(state)) return Blocklogging.isAxial(state);
        return state.is(OffgridTags.CAN_OFFSET) || OffgridSettings.detects() && (Detection.isHeld(state) || Detection.isRooted(state));
    }

    public static boolean canOverlay(BlockState state) {
        if (state.is(OffgridTags.NEVER_OFFGRID) || Detection.isPart(state)) return false;
        return state.is(OffgridTags.CAN_OVERLAY) || Blocklogging.canBlocklog(state) || OffgridSettings.detects() && Detection.isHeld(state);
    }

    public static boolean canShare(BlockState state) {
        return canOverlay(state) && (!Blocklogging.canBlocklog(state) || Blocklogging.isAxial(state));
    }

    public static boolean isRemoval(BlockState state) {
        return state.isAir() || state.getBlock() instanceof LiquidBlock;
    }

    public static boolean isZero(Vec3 offset) {
        return offset.x == 0 && offset.y == 0 && offset.z == 0;
    }

    public static boolean isSitter(BlockState state) {
        return canOffset(state) && !Blocklogging.canBlocklog(state) || Layers.isLayer(state);
    }

    public static boolean obstructed(Level level, Occupant block) {
        return OverlayContext.outside(() -> obstructedInWorld(level, block));
    }

    public static boolean refusesChange(Level level, BlockPos pos, BlockState requested) {
        if (!Transaction.isOpen() || isRemoval(requested)) return false;
        OffgridLevel offgrid = OffgridLevel.of(level);
        Cell cell = offgrid.getCell(pos);
        if (cell == null || !cell.hasOverlays() && cell.offset() == null) return false;
        BlockState current = offgrid.getRealState(pos);
        Occupant block = Occupant.real(pos, current, cell.offset() == null ? Vec3.ZERO : cell.offset());
        if (current.is(requested.getBlock())) return refusesGrowth(level, block, requested);
        if (current.isAir() || current.canBeReplaced()) return false;
        Vec3 offset = keepsSpot(level, block, requested) ? block.offset() : Vec3.ZERO;
        if (!obstructed(level, Occupant.real(pos, requested, offset)) || obstructed(level, block)) return false;
        Transaction.refuse();

        return true;
    }

    private static boolean refusesGrowth(Level level, Occupant block, BlockState requested) {
        if (!Transaction.isUsing(level, block.pos()) || Placement.active() != null || !requested.is(block.state().getBlock()) || !isSitter(block.state())) return false;
        Occupant grown = new Occupant(block.pos(), requested, block.offset(), block.overlay());
        if (!Shapes.joinIsNotEmpty(grown.outline(level), block.outline(level), BooleanOp.ONLY_FIRST)) return false;
        if (!reachesInto(level, block, grown) && (Settling.rest(level, grown) != null || Settling.rest(level, block) == null)) return false;
        Transaction.refuse();

        return true;
    }

    public static BlockState swing(Level level, BlockPos pos, BlockState requested) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (!requested.hasProperty(BlockStateProperties.OPEN) || offgrid.isEmpty() || Scope.get(Scope.EXACT)) return requested;
        Vec3 offset = Offsets.at(level, pos);
        return swing(level, Occupant.real(pos, offgrid.getRealState(pos), offset == null ? Vec3.ZERO : offset), requested);
    }

    private static BlockState swing(Level level, Occupant block, BlockState requested) {
        BlockState state = block.state();
        if (!requested.is(state.getBlock()) || !state.hasProperty(BlockStateProperties.OPEN)) return requested;
        boolean open = state.getValue(BlockStateProperties.OPEN);
        if (requested.getValue(BlockStateProperties.OPEN) == open) return requested;
        Occupant swung = new Occupant(block.pos(), requested, block.offset(), block.overlay());
        Occupant other = Pieces.placedOther(level, block);
        if (!reachesInto(level, block, swung) && (other == null || !reachesInto(level, other, Pieces.other(swung)))) return requested;
        BlockState stuck = open ? requested.setValue(BlockStateProperties.OPEN, true) : Support.closed(requested);
        Swing.stick(block.pos());

        if (stuck == state) {
            Transaction.refuse();
        }

        return stuck;
    }

    private static void clearCovered(ServerLevel level, Occupant swung, BlockState previous) {
        if (!swung.state().is(previous.getBlock()) || !swung.state().hasProperty(BlockStateProperties.OPEN)) return;
        if (swung.state().getValue(BlockStateProperties.OPEN) == previous.getValue(BlockStateProperties.OPEN)) return;

        OverlayContext.runOutside(() -> {
            VoxelShape shape = swung.outline(level);

            for (Occupant other : Occupant.in(level, swung.pos())) {
                VoxelShape covered = other.outline(level, swung.pos());
                if (other.isSame(swung) || !other.state().canBeReplaced() || covered.isEmpty() || Shapes.joinIsNotEmpty(covered, shape, BooleanOp.ONLY_FIRST)) {
                    continue;
                }

                if (other.overlay() != null) {
                    remove(level, other.pos(), other.overlay(), false);
                } else {
                    level.setBlock(other.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        });
    }

    private static boolean reachesInto(Level level, Occupant block, Occupant changed) {
        return OverlayContext.outside(() -> {
            List<Occupant> before = blockers(level, block, block.filled(level), block, true);
            List<Occupant> carried = new ArrayList<>(List.of(block));
            Settling.gatherAbove(level, carried);

            for (Occupant blocker : blockers(level, changed, changed.filled(level), block, true)) {
                if (!cuts(changed, blocker) && !before.contains(blocker) && !carried.contains(blocker)) return true;
            }

            return false;
        });
    }

    public static boolean cuts(Occupant block, Occupant other) {
        return block.isReal() && other.pos().equals(block.pos()) && Blocklogging.of(other.state(), block.state(), other.offset()) != null;
    }

    private static boolean obstructedInWorld(Level level, Occupant block) {
        VoxelShape shape = block.filled(level);
        if (shape.isEmpty()) return false;

        for (Overlay existing : OffgridLevel.of(level).getOverlays(block.pos())) {
            if (existing != block.overlay() && existing.isSamePlacement(block.state(), block.offset())) return true;
        }

        return !blockers(level, block, shape, block, true).isEmpty();
    }

    public static boolean collides(Level level, Occupant block, @Nullable Occupant self, boolean sitters) {
        return !OverlayContext.outside(() -> blockers(level, block, block.inOwnSpace(OverlayShapes.of(block.state(), block.offset())), self, sitters)).isEmpty();
    }

    public static List<Occupant> blockers(Level level, Occupant block, VoxelShape shape, @Nullable Occupant self, boolean sitters) {
        if (shape.isEmpty()) return List.of();
        BlockPos pos = block.pos();
        boolean layer = Layers.isLayer(block.state());
        VoxelShape open = shape;
        AABB bounds = shape.bounds().move(pos);
        BlockPos min = BlockPos.containing(bounds.minX + Support.EPSILON, bounds.minY + Support.EPSILON, bounds.minZ + Support.EPSILON);
        BlockPos max = BlockPos.containing(bounds.maxX - Support.EPSILON, bounds.maxY - Support.EPSILON, bounds.maxZ - Support.EPSILON);
        VoxelShape standing = block.equals(self) ? block.shifted(level) : shape;
        List<Occupant> blockers = new ArrayList<>();

        for (BlockPos cursor : BlockPos.betweenClosed(min, max)) {
            if (!level.hasChunkAt(cursor)) {
                continue;
            }

            for (Occupant occupant : Occupant.in(level, cursor.immutable())) {
                if (occupant.isSame(self) || blockers.contains(occupant) || !sitters && isSitter(occupant.state())) {
                    continue;
                }

                if (occupant.state().canBeReplaced() && (occupant.isReal() && occupant.pos().equals(pos) || Layers.isLayer(occupant.state()))) {
                    continue;
                }

                VoxelShape other = occupant.inOwnSpace(solidOutline(level, occupant)).move(occupant.pos().getX() - pos.getX(), occupant.pos().getY() - pos.getY(), occupant.pos().getZ() - pos.getZ());
                if (!overlap(shape, other) || !overlap(standing, occupant.shifted(level, pos)) || Surfaces.isSeat(level, occupant, block)) {
                    continue;
                }

                boolean shared = occupant.pos().getX() == pos.getX() && occupant.pos().getZ() == pos.getZ();
                if (!layer && shared && Layers.isLayer(occupant.state()) && Shapes.joinIsNotEmpty(other, shape, BooleanOp.ONLY_FIRST)) {
                    continue;
                }

                blockers.add(occupant);
                layer &= shared && (isSitter(occupant.state()) || Blocklogging.canBlocklog(occupant.state()));
                open = Shapes.join(open, other, BooleanOp.ONLY_FIRST);
            }
        }

        return layer && !open.isEmpty() ? List.of() : blockers;
    }

    public static boolean crowds(Level level, BlockPos pos, BlockState state) {
        Occupant self = Occupant.real(pos, OffgridLevel.of(level).getRealState(pos), Vec3.ZERO);
        Occupant placed = Occupant.real(pos, state, Vec3.ZERO);
        List<Occupant> before = blockers(level, self, self.state().canBeReplaced() ? Shapes.empty() : self.filled(level), self, true);

        for (Occupant blocker : blockers(level, placed, placed.inOwnSpace(OverlayShapes.of(state, Vec3.ZERO)), self, true)) {
            if (!before.contains(blocker)) return true;
        }

        Occupant other = self.state().is(state.getBlock()) ? null : Pieces.other(placed);
        return other != null && collides(level, other, other, true);
    }

    private static VoxelShape solidOutline(Level level, Occupant occupant) {
        if (!occupant.isReal()) return occupant.outline(level);
        BlockState raw = Covers.raw(level, occupant.pos(), occupant.state());
        return raw == occupant.state() ? occupant.outline(level) : raw.getShape(level, occupant.pos(), CollisionContext.empty());
    }

    public static boolean overlap(VoxelShape first, VoxelShape second) {
        return !first.isEmpty() && !second.isEmpty() && Shapes.joinIsNotEmpty(first, second, BooleanOp.AND) && !edgeContact(first, second);
    }

    private static boolean edgeContact(VoxelShape first, VoxelShape second) {
        AABB overlap = Shapes.join(first, second, BooleanOp.AND).bounds();
        int thin = 0;
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (overlap.max(axis) - overlap.min(axis) < SLIVER) thin++;
        }
        return thin >= 2;
    }

    public static boolean holds(Level level, Occupant block) {
        return OverlayContext.outside(() -> Support.holds(level, block));
    }

    @Nullable
    public static Overlay add(ServerLevel level, BlockPos host, BlockState state, Vec3 offset, @Nullable CompoundTag tag) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        OffgridChunk data = offgrid.getOrCreateData(host);
        if (data == null) return null;
        if (!offgrid.hasRoom(host)) return null;
        if (obstructed(level, Occupant.planned(host, state, offset))) return null;
        Overlay overlay = new Overlay(data.allocateId(), state, offset, tag);
        overlay.materialize(level, host);
        offgrid.update(host, cell -> cell.with(overlay));
        appear(level, host, overlay);

        if (Blocklogging.canBlocklog(state)) {
            Connections.update(level, host);
        }

        if (Layers.isLayer(state)) {
            Layers.queueUnderside(level, host);
        }

        return overlay;
    }

    public static void appear(ServerLevel level, BlockPos host, Overlay overlay) {
        BlockState state = overlay.getState();
        OverlayContext.run(level, host, overlay, () -> BlockStates.placed(state, level, host, Blocks.AIR.defaultBlockState()));
        updateNeighbours(level, host, state);
    }

    private static void updateNeighbours(ServerLevel level, BlockPos host, BlockState state) {
        level.updateNeighborsAt(host, state.getBlock());

        if (state.isSignalSource()) {
            level.updateNeighborsAt(host.relative(Support.direction(state)), state.getBlock());
        }
    }

    public static boolean dependsOn(Level level, Occupant block, BlockPos changed) {
        return OverlayContext.outside(() -> Support.dependsOn(level, block, changed));
    }

    public static List<Support.Contact> contacts(Level level, Occupant block) {
        return OverlayContext.outside(() -> Support.contacts(level, block));
    }

    public static void reevaluate(ServerLevel level, BlockPos pos) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        Cell cell = offgrid.getCell(pos);
        if (cell == null || cell.isEmpty()) return;
        BlockState state = offgrid.getRealState(pos);

        if (cell.offset() != null && state.isAir()) {
            offgrid.update(pos, existing -> existing.withOffset(null));
        } else if (cell.offset() != null) {
            recheck(level, Occupant.real(pos, state, cell.offset()));
            state = offgrid.getRealState(pos);
        }

        for (Overlay overlay : List.copyOf(offgrid.getOverlays(pos))) {
            if (!offgrid.contains(pos, overlay)) {
                continue;
            }

            if (obstructed(level, Occupant.of(pos, overlay))) {
                destroy(level, pos, overlay);
            } else {
                recheck(level, Occupant.of(pos, overlay));
            }
        }

        if (state.isAir() && offgrid.hasOverlays(pos)) {
            schedulePromotion(level, pos);
        }
    }

    private static void recheck(ServerLevel level, Occupant block) {
        if (canOffset(block.state()) && isSitter(block.state())) {
            Settling.settle(level, block);
        } else if (!holds(level, block) && block.overlay() != null) {
            destroy(level, block.pos(), block.overlay());
        } else if (!holds(level, block)) {
            level.destroyBlock(block.pos(), true);
        }
    }

    public static void remove(Level level, BlockPos host, Overlay overlay, boolean effects) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (!offgrid.contains(host, overlay)) return;
        BlockState state = overlay.getState();
        BlockEntity blockEntity = overlay.getBlockEntity();
        VoxelShape outline = level.isClientSide() ? Shapes.empty() : Occupant.of(host, overlay).outline(level);
        OverlayContext.run(level, host, overlay, () -> BlockStates.removed(state, level, host, Blocks.AIR.defaultBlockState(), blockEntity));
        overlay.discardBlockEntity();
        offgrid.remove(host, overlay, effects);

        if (level instanceof ServerLevel serverLevel) {
            updateNeighbours(serverLevel, host, state);
            revalidate(serverLevel, host);
            release(serverLevel, host, outline);

            if (Blocklogging.canBlocklog(state)) {
                Connections.update(serverLevel, host);
            }

            if (Layers.isLayer(state)) {
                Layers.queueUnderside(serverLevel, host);
            }
        }
    }

    public static void destroy(ServerLevel level, BlockPos host, Overlay overlay) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (!offgrid.contains(host, overlay)) return;
        OverlayContext.run(level, host, overlay, () -> level.destroyBlock(host, true));

        if (offgrid.contains(host, overlay)) {
            remove(level, host, overlay, true);
        }
    }

    @Nullable
    public static Overlay standingOn(Entity entity, BlockPos pos) {
        Cell cell = OffgridLevel.of(entity.level()).getCell(pos);
        if (cell == null || !cell.hasOverlays()) return null;
        AABB box = entity.getBoundingBox();
        Overlay best = null;
        double bestTop = Double.NEGATIVE_INFINITY;

        for (Overlay overlay : cell.overlays()) {
            VoxelShape shape = OverlayShapes.collision(entity.level(), pos, overlay);
            if (shape.isEmpty()) {
                continue;
            }

            AABB bounds = shape.bounds().move(pos);
            if (bounds.maxX <= box.minX + Support.EPSILON || bounds.minX >= box.maxX - Support.EPSILON || bounds.maxZ <= box.minZ + Support.EPSILON || bounds.minZ >= box.maxZ - Support.EPSILON) {
                continue;
            }

            if (Math.abs(bounds.maxY - entity.getY()) > 0.05 || bounds.maxY <= bestTop) {
                continue;
            }

            bestTop = bounds.maxY;
            best = overlay;
        }

        return best;
    }

    public static void harvest(ServerLevel level, BlockPos host, Predicate<BlockState> breakable, Consumer<ItemStack> drops) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        for (Overlay overlay : List.copyOf(offgrid.getOverlays(host))) {
            if (!offgrid.contains(host, overlay)) {
                continue;
            }

            BlockState state = overlay.getState();
            if (!OverlayContext.call(level, host, overlay, () -> breakable.test(state))) {
                continue;
            }

            BlockEntity blockEntity = overlay.getBlockEntity();
            //? if >=26.4 {
            /*List<ItemStack> stacks = OverlayContext.call(level, host, overlay, () -> Block.getDrops(state, level, host, blockEntity, null, ItemStack.EMPTY));
            *///?} else {
            List<ItemStack> stacks = OverlayContext.call(level, host, overlay, () -> Block.getDrops(state, level, host, blockEntity));
            //?}
            remove(level, host, overlay, true);

            for (ItemStack stack : stacks) {
                drops.accept(stack);
            }
        }
    }

    public static void destroyAll(ServerLevel level, BlockPos host) {
        for (Overlay overlay : OffgridLevel.of(level).getOverlays(host)) {
            destroy(level, host, overlay);
        }
    }

    public static void burn(FireBlock fire, Level level, BlockPos pos, int chance, RandomSource random) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (!(level instanceof ServerLevel server) || !offgrid.hasOverlays(pos)) return;

        for (Overlay overlay : offgrid.getOverlays(pos)) {
            int odds = ((FireBlockAccessor) fire).offgrid$getBurnOdds(overlay.getState());
            if (odds > 0 && random.nextInt(chance) < odds) {
                remove(server, pos, overlay, true);
            }
        }
    }

    public static boolean applyState(Level level, BlockPos host, Overlay overlay, BlockState requested, int flags) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (!offgrid.contains(host, overlay)) return !isRemoval(requested) && Placement.commit(level, host, overlay, requested);

        if (isRemoval(requested)) {
            OverlayContext.Frame frame = OverlayContext.at(level, host);
            remove(level, host, overlay, frame != null && frame.hasDestroyEffects());
            return true;
        }

        BlockState oldState = overlay.getState();
        BlockState newState = Blocklogging.refit(level, host, overlay, swing(level, Occupant.of(host, overlay), requested));
        if (newState == null || newState == oldState || refusesGrowth(level, Occupant.of(host, overlay), newState)) return false;

        if (!oldState.is(newState.getBlock()) && worsens(level, host, overlay, oldState, newState)) {
            Transaction.refuse();
            return false;
        }

        VoxelShape outline = level.isClientSide() ? Shapes.empty() : Occupant.of(host, overlay).outline(level);
        offgrid.changeState(host, overlay, newState);

        if (level instanceof ServerLevel serverLevel && (Layers.isLayer(oldState) || Layers.isLayer(newState))) {
            Layers.queueUnderside(serverLevel, host);
        }

        if (level instanceof ServerLevel serverLevel) {
            clearCovered(serverLevel, Occupant.of(host, overlay), oldState);
            revalidate(serverLevel, host);
            release(serverLevel, host, outline);
        }

        if (level instanceof ServerLevel serverLevel && (flags & Block.UPDATE_NEIGHBORS) != 0) {
            serverLevel.updateNeighborsAt(host, oldState.getBlock());

            if (newState.hasAnalogOutputSignal()) {
                serverLevel.updateNeighbourForOutputSignal(host, newState.getBlock());
            }
        }

        return true;
    }

    private static boolean worsens(Level level, BlockPos host, Overlay overlay, BlockState oldState, BlockState newState) {
        Vec3 offset = overlay.getOffset();
        if (!holds(level, new Occupant(host, newState, offset, overlay)) && holds(level, new Occupant(host, oldState, offset, overlay))) return true;
        return obstructed(level, new Occupant(host, newState, offset, overlay)) && !obstructed(level, new Occupant(host, oldState, offset, overlay));
    }

    @Nullable
    public static Cell notifiedCell(Level level, BlockPos pos) {
        if (level.isClientSide()) return null;
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (offgrid.isEmpty()) return null;
        Cell cell = offgrid.getCell(pos);
        if (cell == null || !cell.hasOverlays() || OverlayContext.isActiveAt(level, pos)) return null;
        return cell;
    }

    public static void onBlockChanged(ServerLevel level, BlockPos pos, BlockState oldState, BlockState newState) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        offgrid.getTasks().getMountChanges().add(pos.asLong());
        if (offgrid.isEmpty() && !Growth.covers(newState) && !Detection.isRooted(newState)) return;
        Cell cell = offgrid.getCell(pos);
        if (cell != null && Covers.isCovered(newState) && !cell.isEmpty()) {
            Covers.queue(level, pos);
        } else if (cell != null) {
            if (cell.offset() != null && !oldState.isAir()) {
                release(level, pos, Occupant.real(pos, oldState, cell.offset()).outline(level));
                Signals.updateRelocated(level, pos, oldState, cell.offset());
            }

            if (cell.offset() != null && !keepsOffset(level, pos, oldState, newState, cell.offset())) {
                offgrid.update(pos, existing -> existing.withOffset(null));
            }

            clearCovered(level, Occupant.real(pos, newState, cell.offset() == null ? Vec3.ZERO : cell.offset()), oldState);

            if (cell.hasOverlays() && !Placement.isPlacing(level, pos)) {
                validateHost(level, pos, newState);
            }
        }

        validateNeighbours(level, pos);
        BlockPos above = pos.above();

        for (BlockState state = offgrid.getRealState(above); state.hasOffsetFunction(); state = offgrid.getRealState(above)) {
            release(level, above, OverlayShapes.still(state));
            above = above.above();
        }

        if (newState.isAir()) {
            for (Direction direction : Direction.values()) {
                if (offgrid.hasOverlays(pos.relative(direction))) {
                    schedulePromotion(level, pos.relative(direction));
                }
            }
        }

        if (newState.hasProperty(BlockStateProperties.SNOWY) && !oldState.is(newState.getBlock())) {
            offgrid.getTasks().getUndersides().add(pos.asLong());
        }

        if (!newState.is(oldState.getBlock()) && Offsets.at(level, pos) == null) {
            Growth.sitDown(level, pos, newState);
        }

        FluidState fluid = newState.getFluidState();
        if (!fluid.isEmpty()) {
            flood(level, pos, fluid);
        }

        if (Connections.involves(level, pos)) {
            Connections.update(level, pos);
        }
    }

    public static void forgetOffset(Level level, BlockPos pos) {
        if (Offsets.at(level, pos) != null) {
            OffgridLevel.of(level).update(pos, cell -> cell.withOffset(null));
        }
    }

    private static boolean keepsOffset(ServerLevel level, BlockPos pos, BlockState oldState, BlockState newState, Vec3 offset) {
        if (newState.is(oldState.getBlock())) return true;
        if (isRemoval(newState)) return false;
        if (Covers.isCovered(oldState)) return true;
        if (oldState.isAir()) return (canOffset(newState) || Growth.covers(newState)) && Settling.rest(level, Occupant.real(pos, newState, offset)) != null;
        if (oldState.canBeReplaced()) return false;
        return keepsSpot(level, Occupant.real(pos, oldState, offset), newState);
    }

    private static boolean keepsSpot(Level level, Occupant block, BlockState state) {
        if (canOffset(state)) return true;
        return !state.is(OffgridTags.NEVER_OFFGRID) && turnsInto(level, block, state) && holds(level, Occupant.real(block.pos(), state, block.offset()));
    }

    private static boolean turnsInto(Level level, Occupant block, BlockState state) {
        if (block.state().canBeReplaced() || isRemoval(state) || Placement.isPlacing(level, block.pos())) return false;
        if (!level.isClientSide() || Transaction.isOpen()) return Transaction.isUsing(level, block.pos());
        Spot aside = Spot.within(block.pos(), block.state(), block.offset());

        for (Overlay overlay : OffgridLevel.of(level).getOverlays(aside.cell())) {
            if (overlay.isSamePlacement(block.state(), aside.offset())) return false;
        }

        return true;
    }

    public static void validateHost(ServerLevel level, BlockPos host, BlockState newState) {
        if (newState.isAir()) {
            schedulePromotion(level, host);
            return;
        }

        for (Overlay overlay : OffgridLevel.of(level).getOverlays(host)) {
            if (!OffgridLevel.of(level).contains(host, overlay)) {
                continue;
            }

            Occupant block = Occupant.of(host, overlay);
            if (!isSitter(overlay.getState()) && blockedByHost(level, block)) {
                destroy(level, host, overlay);
            } else {
                recheck(level, block);
            }
        }
    }

    private static boolean blockedByHost(ServerLevel level, Occupant block) {
        for (Occupant blocker : OverlayContext.outside(() -> blockers(level, block, block.filled(level), block, true))) {
            if (blocker.isReal() && blocker.pos().equals(block.pos())) return true;
        }

        return false;
    }

    private static void validateNeighbours(ServerLevel level, BlockPos changed) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        for (Direction direction : Direction.values()) {
            BlockPos neighbour = changed.relative(direction);
            Cell cell = offgrid.getCell(neighbour);
            if (cell == null) {
                continue;
            }

            for (Overlay overlay : cell.overlays()) {
                if (offgrid.contains(neighbour, overlay) && dependsOn(level, Occupant.of(neighbour, overlay), changed)) {
                    recheck(level, Occupant.of(neighbour, overlay));
                }
            }

            if (cell.offset() != null && dependsOn(level, Occupant.real(neighbour, offgrid.getRealState(neighbour), cell.offset()), changed)) {
                offgrid.getTasks().getRevalidations().add(neighbour.asLong());
            }
        }
    }

    private static void revalidate(ServerLevel level, BlockPos changed) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        for (Overlay overlay : offgrid.getOverlays(changed)) {
            if (offgrid.contains(changed, overlay)) {
                recheck(level, Occupant.of(changed, overlay));
            }
        }

        validateNeighbours(level, changed);
    }

    private static void flood(ServerLevel level, BlockPos changed, FluidState fluid) {
        for (Occupant occupant : Occupant.in(level, changed)) {
            if (occupant.overlay() != null) {
                OverlayFluids.settle(level, occupant.pos(), occupant.overlay(), OverlayFluids.around(level, occupant.pos(), occupant.state(), occupant.offset(), changed, fluid));
            } else if (!isZero(occupant.offset()) && OverlayFluids.washesAway(occupant.state())) {
                level.destroyBlock(occupant.pos(), true);
            }
        }
    }

    public static void release(ServerLevel level, BlockPos pos, VoxelShape shape) {
        if (shape.isEmpty()) return;
        OffgridLevel offgrid = OffgridLevel.of(level);
        AABB bounds = shape.bounds().deflate(Support.EPSILON).move(pos);

        for (BlockPos reached : BlockPos.betweenClosed(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ), BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) {
            offgrid.getTasks().getRevalidations().add(reached.asLong());

            for (Direction direction : Direction.values()) {
                offgrid.getTasks().getRevalidations().add(reached.relative(direction).asLong());
            }
        }
    }

    public static void recheckAt(ServerLevel level, BlockPos pos) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        Cell cell = offgrid.getCell(pos);
        if (cell == null) return;
        BlockState state = offgrid.getRealState(pos);

        if (cell.offset() != null && !state.isAir()) {
            recheck(level, Occupant.real(pos, state, cell.offset()));
        }

        for (Overlay overlay : offgrid.getOverlays(pos)) {
            if (offgrid.contains(pos, overlay)) {
                recheck(level, Occupant.of(pos, overlay));
            }
        }
    }

    public static boolean canMakeRoom(Level level, BlockPos pos, BlockState state, Vec3 offset) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        BlockState resident = offgrid.getRealState(pos);
        if (resident.isAir() || !canOverlay(resident)) return false;
        Vec3 stored = Offsets.at(level, pos);
        BlockPos aside = Spot.within(pos, resident, stored == null ? Vec3.ZERO : stored).cell();
        if (!offgrid.hasRoom(aside) || aside.equals(pos) && state.is(OffgridTags.NO_OVERLAYS)) return false;
        VoxelShape shape = state.getFluidState().isEmpty() ? Occupant.real(pos, state, offset).inOwnSpace(OverlayShapes.of(state, offset)) : Shapes.block();
        VoxelShape residentShape = Occupant.real(pos, resident, stored == null ? Vec3.ZERO : stored).filled(level);
        return !Shapes.joinIsNotEmpty(shape, residentShape, BooleanOp.AND);
    }

    public static void makeRoom(LevelChunk chunk, BlockPos pos, BlockState state) {
        Level level = chunk.getLevel();
        if (state.isAir() || state.is(Blocks.MOVING_PISTON) || OverlayContext.isActiveAt(level, pos)) return;
        Vec3 stored = Offsets.at(level, pos);
        Placement.Plan plan = Placement.active();
        boolean placing = plan != null && plan.isSharing() && !plan.isCommitted() && plan.getLevel() == level && plan.getCell().equals(pos);
        if (!placing && (stored == null || canOffset(state))) return;
        BlockState resident = chunk.getBlockState(pos);
        if (!placing && (resident.is(state.getBlock()) || turnsInto(level, Occupant.real(pos, resident, stored), state))) return;
        if (!canMakeRoom(level, pos, state, placing ? plan.getOffset() : Vec3.ZERO)) return;

        if (placing) {
            plan.markCommitted();
        }

        moveAside(chunk, pos, resident, stored == null ? Vec3.ZERO : stored);
    }

    private static void moveAside(LevelChunk chunk, BlockPos pos, BlockState resident, Vec3 offset) {
        Level level = chunk.getLevel();
        Spot aside = Spot.within(pos, resident, offset);
        int id = Placement.allocateId(level, aside.cell());
        if (id == -1) return;
        Overlay moved = new Overlay(id, resident, aside.offset(), BlockEntities.saveAt(level, pos));
        boolean ticking = level instanceof ServerLevel server && server.getBlockTicks().hasScheduledTick(pos, resident.getBlock());
        level.removeBlockEntity(pos);
        chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, Blocks.AIR.defaultBlockState());
        moved.materialize(level, aside.cell());
        OffgridLevel.of(level).update(pos, cell -> cell.withOffset(null));
        OffgridLevel.of(level).update(aside.cell(), cell -> cell.with(moved));

        if (ticking) {
            OverlayTicker.schedule((ServerLevel) level, aside.cell(), moved, level.getGameTime() + 1);
        }
    }

    public static boolean willSettle(Level level, Occupant block) {
        if (!(level instanceof ServerLevel) || !isSitter(block.state()) || Settling.rest(level, block) == null) return false;
        OffgridLevel.of(level).getTasks().getRevalidations().add(block.pos().asLong());

        return true;
    }

    public static void schedulePromotion(ServerLevel level, BlockPos pos) {
        OffgridLevel.of(level).getTasks().getPromotions().add(pos.asLong());
    }

    public static void promote(ServerLevel level, BlockPos host) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        BlockState current = offgrid.getRealState(host);
        if (!current.isAir()) {
            validateHost(level, host, current);
            Settling.returnHome(level, host);
            return;
        }

        Occupant promoted = settleFirst(level, host);
        if (promoted == null) return;
        makeReal(level, promoted, new Spot(host, promoted.offset()));
        validateHost(level, host, offgrid.getRealState(host));
    }

    @Nullable
    private static Occupant settleFirst(ServerLevel level, BlockPos host) {
        OffgridLevel offgrid = OffgridLevel.of(level);

        while (offgrid.hasOverlays(host)) {
            Occupant chosen = null;

            for (Overlay overlay : offgrid.getOverlays(host)) {
                Occupant candidate = Occupant.of(host, overlay);
                Vec3 rest = isSitter(overlay.getState()) ? Settling.rest(level, candidate) : holds(level, candidate) ? overlay.getOffset() : null;
                if (rest != null && (chosen == null || candidate.at(rest).outranks(chosen))) {
                    chosen = candidate.at(rest);
                }
            }

            if (chosen == null) {
                destroyAll(level, host);
                return null;
            }

            recheck(level, Occupant.of(host, chosen.overlay()));
            Overlay settled = offgrid.getOverlay(host, chosen.overlay().getId());
            if (settled != null) return Occupant.of(host, settled);
        }

        return null;
    }

    public static void makeReal(ServerLevel level, Occupant block, Spot spot) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        Overlay overlay = block.overlay();
        BlockPos from = block.pos();
        BlockPos pos = spot.cell();
        CompoundTag tag = overlay.saveBlockEntity();
        OffgridChunk data = offgrid.getData(from);
        OptionalLong trigger = data == null ? OptionalLong.empty() : data.getTrigger(from.asLong(), overlay.getId());
        offgrid.updateSilently(pos, cell -> cell.withOffset(isZero(spot.offset()) ? null : spot.offset()));
        offgrid.sync(pos);
        overlay.discardBlockEntity();
        offgrid.updateSilently(from, cell -> cell.without(overlay));
        BlockState reshaped = Block.updateFromNeighbourShapes(overlay.getState(), level, pos);
        BlockState state = reshaped.isAir() ? overlay.getState() : reshaped;
        level.setBlock(pos, state, Block.UPDATE_ALL);
        BlockEntity real = level.getBlockEntity(pos);

        if (tag != null && real != null) {
            BlockEntities.load(real, tag, level.registryAccess());
            real.setChanged();
        }

        if (trigger.isPresent()) {
            level.scheduleTick(pos, state.getBlock(), (int) Math.max(1, trigger.getAsLong() - level.getGameTime()));
        }

        if (!from.equals(pos)) {
            Signals.refresh(level, pos);
        }

        Signals.updateRelocated(level, pos, state, spot.offset());

        broadcastBlock(level, pos, real);
        offgrid.getTasks().getSyncs().add(from.asLong());
        offgrid.getTasks().getSyncs().add(pos.asLong());
    }

    public static void replaceOverlay(Level level, BlockPos pos, BlockState state) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (offgrid.isEmpty() || Placement.active() != null || !canOverlay(state)) return;
        Vec3 offset = Offsets.at(level, pos);
        Spot home = new Spot(pos, offset == null ? Vec3.ZERO : offset);

        for (BlockPos cell : new LinkedHashSet<>(List.of(pos, Spot.within(pos, state, home.offset()).cell()))) {
            for (Overlay overlay : offgrid.getOverlays(cell)) {
                if (!overlay.getState().is(state.getBlock()) || overlay.getOffset().distanceToSqr(home.from(cell)) > Support.EPSILON) {
                    continue;
                }

                CompoundTag tag = overlay.saveBlockEntity();
                BlockEntity real = level.getBlockEntity(pos);

                if (tag != null && real != null) {
                    BlockEntities.load(real, tag, level.registryAccess());
                }

                overlay.discardBlockEntity();
                offgrid.update(cell, existing -> existing.without(overlay));
                return;
            }
        }
    }

    private static void broadcastBlock(ServerLevel level, BlockPos pos, @Nullable BlockEntity blockEntity) {
        ClientboundBlockUpdatePacket update = new ClientboundBlockUpdatePacket(level, pos);
        Packet<ClientGamePacketListener> data = blockEntity == null ? null : blockEntity.getUpdatePacket();

        for (ServerPlayer player : OffgridLevel.of(level).getPlayersTracking(pos)) {
            ImmersivePortals.sending(level, player, () -> {
                player.connection.send(update);

                if (data != null) {
                    player.connection.send(data);
                }
            });
        }
    }
}
