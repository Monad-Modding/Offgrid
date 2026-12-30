package dev.tazer.offgrid.world;

import dev.tazer.offgrid.OffgridSettings;
import dev.tazer.offgrid.mixin.access.BlockItemAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

public class Placement {

    private static final List<BiFunction<BlockItem, BlockPlaceContext, BlockState>> STATE_FALLBACKS = new ArrayList<>();

    private static int nextClientId = -2;

    public static void addStateFallback(BiFunction<BlockItem, BlockPlaceContext, BlockState> fallback) {
        STATE_FALLBACKS.add(fallback);
    }

    public static InteractionResult place(BlockItem item, BlockPlaceContext clicked, Function<BlockPlaceContext, InteractionResult> vanilla) {
        if (Scope.get(Scope.PLAN) != null || !placesHeld(item, clicked)) return vanilla.apply(clicked);
        BlockPlaceContext sunk = sink(item, clicked);
        if (sunk != clicked) {
            InteractionResult result = placeSunk(item, sunk, vanilla);
            if (result.consumesAction()) return result;
        }

        BlockPlaceContext context = touching(clicked);
        BlockState placing = item.getBlock().defaultBlockState();
        boolean supported = Overlays.canOffset(placing) || Blocklogging.canBlocklog(placing) || Layers.isLayer(placing);
        Decision decision = supported ? decide(item, context) : Decision.VANILLA_DECISION;
        return switch (decision.kind()) {
            case VANILLA -> replacesOverlay(context) ? fail(context) : OverlayContext.outside(() -> placeVanilla(item, context, vanilla));
            case PLAIN -> within(Plan.unassisted(context.getLevel(), context.getClickedPos()), () -> vanilla.apply(context));
            case FAIL -> fail(context);
            case ADD -> addTo(context, decision, vanilla);
            case OFFSET -> placeOffset(context, decision, vanilla);
            case OVERLAY -> placeOverlay(context, decision, vanilla);
        };
    }

    private static BlockPlaceContext sink(BlockItem item, BlockPlaceContext context) {
        Level level = context.getLevel();
        if (context.getClickedFace() != Direction.UP || !OffgridSettings.of(level).allowsLayering()) return context;
        BlockPos clicked = context.getClickedPos();
        Occupant under = clickedOn(level, context.replacingClickedOnBlock() ? clicked : clicked.below());
        BlockHitResult hit = null;

        if (under != null && Layers.passes(item.getBlock().defaultBlockState(), under)) {
            Support.Contact landing = Layers.landing(level, item.getBlock().defaultBlockState(), under);
            if (landing == null) return context;
            hit = new BlockHitResult(new Vec3(context.getClickLocation().x, landing.location().y, context.getClickLocation().z), Direction.UP, landing.cell(), false);
            under = Surfaces.topAt(level, landing.cell(), landing.location());
        }

        if (under == null) return context;
        double height = hit == null ? context.getClickLocation().y : hit.getLocation().y;

        if (Layers.sinks(item.getBlock().defaultBlockState()) && under.isReal() && Overlays.isZero(under.offset())) {
            double step = Layers.floorOn(level, under.pos(), null);
            if (step > 0 && Math.abs(under.pos().getY() + step - height) > Support.EPSILON) {
                hit = new BlockHitResult(new Vec3(context.getClickLocation().x, under.pos().getY() + step, context.getClickLocation().z), Direction.UP, under.pos(), false);
            }
        }

        if (hit == null) return context;
        BlockHitResult sunk = hit;
        return OverlayContext.outside(() -> new CellPlaceContext(context, sunk));
    }

    private static InteractionResult placeSunk(BlockItem item, BlockPlaceContext context, Function<BlockPlaceContext, InteractionResult> vanilla) {
        Level level = context.getLevel();
        Vec3 location = context.getClickLocation();
        BlockPos pos = Layers.floorAt(level, context.getClickedPos().below(), location.y) > 0 ? context.getClickedPos().below() : context.getClickedPos();
        Overlay snow = Layers.sinks(item.getBlock().defaultBlockState()) ? Layers.snowAt(level, pos, location.y) : null;
        if (snow == null) return OverlayContext.outside(() -> place(item, context, vanilla));
        double height = OverlayShapes.still(snow.getState()).max(Direction.Axis.Y);
        BlockHitResult hit = new BlockHitResult(location.add(0, height, 0), Direction.UP, pos, false);
        return OverlayContext.call(level, pos, snow, () -> place(item, new CellPlaceContext(context, hit), vanilla));
    }

    private static BlockPlaceContext touching(BlockPlaceContext context) {
        if (context.replacingClickedOnBlock()) return context;
        Direction face = context.getClickedFace();
        BlockPos clicked = context.getClickedPos().relative(face.getOpposite());
        if (OffgridLevel.of(context.getLevel()).getCell(clicked) == null) return context;
        BlockPos touched = Surfaces.touched(clicked, face, context.getClickLocation());
        return touched.equals(clicked) ? context : new CellPlaceContext(context, touched.relative(face));
    }

    private static boolean placesHeld(BlockItem item, BlockPlaceContext context) {
        Item held = context.getItemInHand().getItem();
        return held == item || !(held instanceof BlockItem);
    }

    @Nullable
    private static BlockState placementState(BlockItem item, BlockPlaceContext context) {
        if (context.getItemInHand().getItem() == item) {
            BlockState held = ((BlockItemAccessor) item).offgrid$getPlacementState(context);
            return held != null ? held : fallbackState(item, context);
        }
        BlockState state = item.getBlock().getStateForPlacement(context);
        if (state == null) return null;
        if (!state.canSurvive(context.getLevel(), context.getClickedPos())) return null;
        if (!context.getLevel().isUnobstructed(state, context.getClickedPos(), CollisionContext.empty())) return null;
        return state;
    }

    @Nullable
    private static BlockState fallbackState(BlockItem item, BlockPlaceContext context) {
        for (BiFunction<BlockItem, BlockPlaceContext, BlockState> fallback : STATE_FALLBACKS) {
            BlockState alternative = fallback.apply(item, context);
            if (alternative != null) return alternative;
        }
        return null;
    }

    @Nullable
    private static BlockState placementState(BlockItem item, BlockPlaceContext context, Plan plan) {
        BlockPos pos = context.getClickedPos();
        BlockState resident = OffgridLevel.of(plan.getLevel()).getRealState(pos);
        if (resident.isAir() || resident.canBeReplaced()) return within(plan, () -> placementState(item, context));
        return within(plan, () -> OverlayContext.call(plan.getLevel(), pos, blank(resident), () -> placementState(item, context)));
    }

    private static Overlay blank(BlockState resident) {
        return new Overlay(-1, source(resident.getFluidState()).createLegacyBlock(), Vec3.ZERO, null);
    }

    private static Decision decide(BlockItem item, BlockPlaceContext context) {
        Level level = context.getLevel();
        boolean replacing = context.replacingClickedOnBlock();
        OffgridLevel offgrid = OffgridLevel.of(level);
        Decision added = replacing ? planAdding(item, context, clickedOn(level, context.getClickedPos())) : null;
        if (added != null) return added;
        if (replacing && !Blocklogging.isBlockloggable(Covers.raw(level, context.getClickedPos(), offgrid.getRealState(context.getClickedPos())))) return Decision.VANILLA_DECISION;
        OffgridSettings settings = OffgridSettings.of(level);
        if (settings.allowsLayering() && Layers.isLayer(item.getBlock().defaultBlockState())) {
            Decision layer = OverlayContext.outside(() -> planLayer(item, context));
            if (layer != null) return layer;
        }

        if (settings.allowsBlocklogging() && Blocklogging.canBlocklog(item.getBlock().defaultBlockState())) {
            Decision blocklog = OverlayContext.outside(() -> planBlocklog(item, context));
            if (blocklog != null) return blocklog;
        }

        if (!settings.offsetting()) return Decision.VANILLA_DECISION;
        if (replacing) return planReplacing(item, context, settings);
        Direction face = context.getClickedFace();
        BlockState state = placementState(item, context, Plan.probe(level, context.getClickedPos(), face));
        Decision adding = state == null ? null : OverlayContext.outside(() -> planAddingBeside(item, context, state));
        if (adding != null) return adding;
        Decision decision = planAgainst(context, state, settings);
        if (decision.kind() != Kind.FAIL) return decision;
        BlockState plain = placementState(item, context, Plan.unassisted(level, context.getClickedPos()));
        if (plain != null) {
            Decision fallback = plain == state ? decision : planAgainst(context, plain, settings);
            if (fallback.kind() == Kind.VANILLA || fallback == Decision.UNHELD_DECISION && restsOnGrid(level, context.getClickedPos(), plain)) return Decision.PLAIN_DECISION;
            if (fallback.kind() != Kind.FAIL) return fallback;
        }

        return OverlayContext.outside(() -> planNearby(context, state, settings));
    }

    private static Decision planNearby(BlockPlaceContext context, BlockState state, OffgridSettings settings) {
        Level level = context.getLevel();
        Direction face = context.getClickedFace();
        BlockPos target = context.getClickedPos();
        if (!Support.heldFrom(state, face.getOpposite())) return Decision.FAIL_DECISION;

        for (Spot spot : Surfaces.spotsNear(level, target.relative(face.getOpposite()), face, context.getClickLocation(), state)) {
            Decision decision = planAt(level, spot, state, target, settings, null);
            if (decision.kind() != Kind.FAIL) return decision;
        }

        return Decision.FAIL_DECISION;
    }

    private static Occupant clickedOn(Level level, BlockPos pos) {
        OverlayContext.Frame frame = OverlayContext.at(level, pos);
        if (frame != null && frame.getOverlay() != null) return Occupant.of(pos, frame.getOverlay());
        Vec3 offset = Offsets.at(level, pos);
        return Occupant.real(pos, OffgridLevel.of(level).getRealState(pos), offset == null ? Vec3.ZERO : offset);
    }

    @Nullable
    private static Decision planAdding(BlockItem item, BlockPlaceContext context, Occupant pile) {
        if (pile.state().isAir() || !Overlays.canOffset(pile.state()) || pile.isReal() && Layers.isLayer(pile.state())) return null;
        Level level = context.getLevel();
        BlockState added = inside(level, pile, () -> pile.state().canBeReplaced(context) ? item.getBlock().getStateForPlacement(context) : null);
        if (added == null || added == pile.state() || !added.is(pile.state().getBlock())) return null;
        Occupant grown = new Occupant(pile.pos(), added, pile.offset(), pile.overlay());
        if (pile.isReal() && Overlays.isZero(pile.offset())) return Decision.VANILLA_DECISION;
        return Overlays.holds(level, grown) && !Overlays.obstructed(level, grown) ? new Decision(Kind.ADD, pile.pos(), pile.offset(), added, pile) : Decision.FAIL_DECISION;
    }

    @Nullable
    private static Decision planAddingBeside(BlockItem item, BlockPlaceContext context, BlockState state) {
        Level level = context.getLevel();
        BlockPos target = context.getClickedPos();
        Direction face = Support.direction(state).getOpposite();
        BlockPos surface = target.relative(face.getOpposite());
        Vec3 location = face == context.getClickedFace() ? context.getClickLocation() : Vec3.atCenterOf(target).relative(face.getOpposite(), 0.5);

        for (BlockPos cell : List.of(target, surface)) {
            for (Occupant pile : Occupant.in(level, cell)) {
                if (!pile.state().is(state.getBlock()) || !isAt(level, pile, Surfaces.spotFor(level, surface, face, location, state, pile), state, target)) {
                    continue;
                }

                Decision decision = planAdding(item, new CellPlaceContext(context, pile.pos()), pile);
                if (decision != null) return decision;
            }
        }

        return null;
    }

    private static boolean isAt(Level level, Occupant pile, @Nullable Spot spot, BlockState state, BlockPos target) {
        if (spot == null) return pile.isReal() && pile.pos().equals(target) && Overlays.isZero(pile.offset());
        Vec3 offset = spot.from(pile.pos());
        return offset.distanceToSqr(pile.offset()) <= Support.EPSILON || Shapes.joinIsNotEmpty(OverlayShapes.of(state, offset), pile.outline(level), BooleanOp.AND);
    }

    private static <T> T inside(Level level, Occupant block, Supplier<T> action) {
        return block.isReal() ? action.get() : OverlayContext.call(level, block.pos(), block.overlay(), action);
    }

    private static boolean restsOnGrid(Level level, BlockPos pos, BlockState state) {
        Occupant block = Occupant.real(pos, state, Vec3.ZERO);
        VoxelShape shape = block.inOwnSpace(OverlayShapes.of(state, Vec3.ZERO));
        Direction face = Support.direction(state).getOpposite();
        if (shape.isEmpty() || !Pieces.fits(level, block, null, true) || !Surfaces.touches(level, pos, face, shape.bounds().move(pos))) return false;
        BlockPos surface = pos.relative(face.getOpposite());
        Vec3 flush = Surfaces.nearestOn(level, surface, face, Vec3.atCenterOf(pos).relative(face.getOpposite(), 0.5), null);
        Spot spot = Surfaces.spotFor(level, surface, face, flush, state, null);
        return spot == null || Overlays.isZero(spot.offset());
    }

    private static Decision planReplacing(BlockItem item, BlockPlaceContext context, OffgridSettings settings) {
        Level level = context.getLevel();
        BlockPos target = context.getClickedPos();
        BlockState state = within(Plan.probe(level, target, Direction.UP), () -> placementState(item, context));
        if (state == null || !Overlays.canOffset(state) || OffgridLevel.of(level).getRealState(target).is(state.getBlock())) return Decision.VANILLA_DECISION;
        if (Blocklogging.canBlocklog(state) || Support.direction(state) != Direction.DOWN) return Decision.VANILLA_DECISION;
        Vec3 stored = Offsets.at(level, target);
        Occupant replaced = Occupant.real(target, OffgridLevel.of(level).getRealState(target), stored == null ? Vec3.ZERO : stored);
        Decision decision = OverlayContext.outside(() -> plan(level, Vec3.atBottomCenterOf(target), state, Direction.UP, target, settings, replaced));
        return decision.kind() == Kind.FAIL ? Decision.VANILLA_DECISION : decision;
    }

    private static Decision planAgainst(BlockPlaceContext context, @Nullable BlockState state, OffgridSettings settings) {
        if (state == null || !Overlays.canOffset(state)) return Decision.VANILLA_DECISION;
        Level level = context.getLevel();
        BlockPos target = context.getClickedPos();
        Direction face = context.getClickedFace();
        boolean against = Support.heldFrom(state, face.getOpposite());
        if (against && Pieces.extendsColumn(level, target, state)) return Decision.VANILLA_DECISION;
        if (!against && (Blocklogging.canBlocklog(state) || state.hasProperty(BlockStateProperties.HALF))) return Decision.VANILLA_DECISION;
        Direction held = against ? face : Support.direction(state).getOpposite();
        BlockPos surface = target.relative(held.getOpposite());
        Vec3 location = against ? context.getClickLocation() : Vec3.atCenterOf(target).relative(held.getOpposite(), 0.5);
        if (Occupant.in(level, surface).isEmpty()) return Decision.VANILLA_DECISION;
        return OverlayContext.outside(() -> plan(level, location, state, held, target, settings, null));
    }

    @Nullable
    private static Decision planLayer(BlockItem item, BlockPlaceContext context) {
        Level level = context.getLevel();

        if (context.getClickedFace() != Direction.UP || context.replacingClickedOnBlock()) return null;
        double step = Layers.floorAt(level, context.getClickedPos().below(), context.getClickLocation().y);
        BlockPos cell = step > 0 ? context.getClickedPos().below() : context.getClickedPos();
        Vec3 offset = new Vec3(0, step, 0);
        if (!level.hasChunkAt(cell) || Math.abs(context.getClickLocation().y - cell.getY() - step) > 2 * Support.EPSILON) return null;
        OffgridLevel offgrid = OffgridLevel.of(level);
        BlockState real = offgrid.getRealState(cell);
        if (Covers.snow(level, cell, real) > 0) return null;
        BlockState host = Covers.raw(level, cell, real);
        if (!Layers.isHost(host)) return null;
        if (step == 0 && Layers.layerIn(level, cell) != null) return null;
        if (!offgrid.hasRoom(cell)) return null;
        BlockPlaceContext inside = new CellPlaceContext(context, cell);
        Overlay probe = new Overlay(-1, Blocks.AIR.defaultBlockState(), offset, null);
        BlockState placed = OverlayContext.call(level, cell, probe, () -> placementState(item, inside));
        if (placed == null) return null;
        if (!Layers.isLayer(placed)) return null;
        if (Blocklogging.of(placed, host, offset) == null) return null;
        Occupant layer = Occupant.planned(cell, placed, offset);
        if (!Overlays.holds(level, layer) || Overlays.obstructed(level, layer)) return null;
        return new Decision(Kind.OVERLAY, cell, offset, placed, null);
    }

    @Nullable
    private static Decision planBlocklog(BlockItem item, BlockPlaceContext context) {
        Level level = context.getLevel();
        Direction face = context.getClickedFace();
        Vec3 click = context.getClickLocation();
        BlockPos cell = BlockPos.containing(click.x + face.getStepX() * Support.EPSILON, click.y + face.getStepY() * Support.EPSILON, click.z + face.getStepZ() * Support.EPSILON);
        if (!level.hasChunkAt(cell)) return null;
        OffgridLevel offgrid = OffgridLevel.of(level);
        BlockState host = Covers.raw(level, cell, offgrid.getRealState(cell));
        if (!Blocklogging.isBlockloggable(host)) return null;
        if (Layers.isLayer(host)) return null;
        if (!offgrid.hasRoom(cell)) return null;
        BlockPlaceContext inside = new CellPlaceContext(context, cell);
        Overlay probe = new Overlay(-1, Blocks.AIR.defaultBlockState(), Vec3.ZERO, null);
        BlockState placed = OverlayContext.call(level, cell, probe, () -> placementState(item, inside));
        if (placed == null) return null;
        BlockState state = Connections.straight(placed);
        Vec3 offset = blocklogOffset(level, cell, context.getClickedPos().relative(face.getOpposite()), face, host, state, click);
        if (offset == null) return null;
        return new Decision(Kind.OVERLAY, cell, offset, state, null);
    }

    @Nullable
    private static Vec3 blocklogOffset(Level level, BlockPos cell, BlockPos clicked, Direction face, BlockState host, BlockState state, Vec3 click) {
        for (Vec3 centred : Surfaces.centresOn(level, clicked, face, click, state)) {
            Vec3 offset = Blocklogging.lateral(state, centred);
            if (Blocklogging.of(state, host, offset) != null && !Overlays.obstructed(level, Occupant.planned(cell, state, offset))) return offset;
        }

        return null;
    }

    private static Decision plan(Level level, Vec3 location, BlockState state, Direction face, BlockPos target, OffgridSettings settings, @Nullable Occupant replaced) {
        BlockPos support = target.relative(face.getOpposite());
        Spot spot = Surfaces.spotFor(level, support, face, location, state, replaced);
        return spot == null ? Decision.UNHELD_DECISION : planAt(level, spot, state, target, settings, replaced);
    }

    private static Decision planAt(Level level, Spot spot, BlockState state, BlockPos target, OffgridSettings settings, @Nullable Occupant replaced) {
        BlockPos cell = spot.cell();
        Vec3 offset = Blocklogging.lateral(state, spot.offset());
        if (replaced == null) {
            offset = Settling.restOf(level, cell, state, offset);
        }

        if (offset == null || !Pieces.fits(level, Occupant.real(cell, state, offset), replaced, true)) return Decision.FAIL_DECISION;
        if (!Overlays.isZero(offset) && !Overlays.holds(level, replaced == null ? Occupant.planned(cell, state, offset) : Occupant.real(cell, state, offset))) return Decision.FAIL_DECISION;
        BlockState resident = OffgridLevel.of(level).getRealState(cell);
        if (resident.getFluidState().isEmpty() && OverlayFluids.washesAway(state) && !OverlayFluids.around(level, cell, state, offset, null, null).isEmpty()) return Decision.FAIL_DECISION;

        if (resident.isAir() || resident.canBeReplaced()) {
            if (Overlays.isZero(offset) && cell.equals(target)) return Decision.VANILLA_DECISION;
            return new Decision(Kind.OFFSET, cell, offset, state, null);
        }

        if (!settings.allowsOverlaying()) return Decision.FAIL_DECISION;
        return share(level, cell, resident, offset, state);
    }

    private static Decision share(Level level, BlockPos cell, BlockState resident, Vec3 offset, BlockState state) {
        Vec3 stored = Offsets.at(level, cell);
        boolean first = Occupant.planned(cell, state, offset).outranks(Occupant.real(cell, resident, stored == null ? Vec3.ZERO : stored));
        if (first && Overlays.canMakeRoom(level, cell, state, offset)) return new Decision(Kind.OFFSET, cell, offset, state, null);
        Spot spot = Spot.within(cell, state, offset);
        if (!Overlays.canShare(state) || !OffgridLevel.of(level).hasRoom(spot.cell())) return Decision.FAIL_DECISION;
        return new Decision(Kind.OVERLAY, spot.cell(), spot.offset(), state, null);
    }

    private static boolean replacesOverlay(BlockPlaceContext context) {
        if (OverlayContext.current() == null || !context.replacingClickedOnBlock()) return false;
        return !OffgridLevel.of(context.getLevel()).getRealState(context.getClickedPos()).isAir();
    }

    private static InteractionResult placeVanilla(BlockItem item, BlockPlaceContext context, Function<BlockPlaceContext, InteractionResult> vanilla) {
        Level level = context.getLevel();
        BlockPos cell = context.getClickedPos();
        if (!level.hasChunkAt(cell)) return vanilla.apply(context);

        if (context.canPlace()) {
            BlockState state = placementState(item, context);
            return state != null && Overlays.crowds(level, cell, state) ? fail(context) : vanilla.apply(context);
        }

        BlockState resident = OffgridLevel.of(level).getRealState(cell);
        if (!OffgridSettings.of(level).allowsOverlaying() || resident.isAir() || !Overlays.canOverlay(resident) && !Overlays.canShare(item.getBlock().defaultBlockState())) return vanilla.apply(context);
        BlockState state = OverlayContext.call(level, cell, blank(resident), () -> placementState(item, new SharedPlaceContext(context, cell)));
        Vec3 offset = state == null ? null : Settling.restOf(level, cell, state, Vec3.ZERO);
        if (offset == null || Overlays.collides(level, Occupant.real(cell, state, offset), null, true)) return vanilla.apply(context);
        Decision decision = share(level, cell, resident, offset, state);
        return switch (decision.kind()) {
            case OFFSET -> placeOffset(context, decision, vanilla);
            case OVERLAY -> placeOverlay(context, decision, vanilla);
            default -> vanilla.apply(context);
        };
    }

    private static InteractionResult addTo(BlockPlaceContext context, Decision decision, Function<BlockPlaceContext, InteractionResult> vanilla) {
        Level level = context.getLevel();
        Occupant pile = decision.pile();
        InteractionResult result = inside(level, pile, () -> vanilla.apply(new CellPlaceContext(context, pile.pos())));

        if (level instanceof ServerLevel serverLevel && !pile.isReal() && pile.overlay().getBlockEntity() != null) {
            OffgridLevel.of(serverLevel).sync(pile.pos());
        }

        return result;
    }

    private static InteractionResult placeOffset(BlockPlaceContext context, Decision decision, Function<BlockPlaceContext, InteractionResult> vanilla) {
        Level level = context.getLevel();
        BlockPos cell = decision.cell();
        OffgridLevel offgrid = OffgridLevel.of(level);
        BlockState resident = offgrid.getRealState(cell);
        boolean sharing = !resident.isAir() && !resident.canBeReplaced();
        BlockPlaceContext inside = sharing ? new SharedPlaceContext(context, cell) : cell.equals(context.getClickedPos()) ? context : new CellPlaceContext(context, cell);
        InteractionResult result = within(Plan.offset(level, cell, decision, sharing), () -> vanilla.apply(inside));
        BlockState placed = offgrid.getRealState(cell);
        if (!result.consumesAction()) return result;

        if (Overlays.canOffset(placed)) {
            Occupant other = Pieces.placedOther(level, Occupant.real(cell, placed, decision.offset()));
            Vec3 offset = Overlays.isZero(decision.offset()) ? null : decision.offset();
            offgrid.update(cell, existing -> existing.withOffset(offset));

            if (other != null) {
                offgrid.update(other.pos(), existing -> existing.withOffset(offset));
            }

            if (level instanceof ServerLevel serverLevel) {
                serverLevel.updateNeighborsAt(cell, placed.getBlock());
                Overlays.release(serverLevel, cell, Occupant.real(cell, placed, decision.offset()).outline(level));
                Signals.updateRelocated(serverLevel, cell, placed, decision.offset());
            }
        }

        if (level instanceof ServerLevel serverLevel) {
            Overlays.validateHost(serverLevel, cell, placed);
            Signals.refresh(serverLevel, cell);
        }

        return result;
    }

    private static InteractionResult placeOverlay(BlockPlaceContext context, Decision decision, Function<BlockPlaceContext, InteractionResult> vanilla) {
        Level level = context.getLevel();
        BlockPos cell = decision.cell();
        int id = allocateId(level, cell);
        if (id == -1) return fail(context);
        FluidState fluid = OverlayFluids.around(level, cell, decision.state(), decision.offset(), null, null);
        Overlay blank = new Overlay(id, source(fluid).createLegacyBlock(), decision.offset(), null);
        Plan plan = Plan.overlay(level, cell, decision, blank);
        BlockPlaceContext inside = new CellPlaceContext(context, cell);
        InteractionResult result = within(plan, () -> OverlayContext.call(level, cell, blank, () -> vanilla.apply(inside)));
        if (!plan.isCommitted()) return result.consumesAction() ? fail(context) : result;

        if (context.getPlayer() != null) {
            OverlayFocus.focus(level, context.getPlayer(), cell, blank);
        }

        if (level instanceof ServerLevel serverLevel && blank.getBlockEntity() != null && OffgridLevel.of(level).contains(cell, blank)) {
            OffgridLevel.of(serverLevel).sync(cell);
        }

        return result;
    }

    public static boolean placeShared(ServerLevel level, BlockPos cell, Vec3 offset, BlockState state, Runnable placing) {
        Occupant planned = Occupant.planned(cell, state, offset);
        if (!Overlays.canShare(state) || !OffgridLevel.of(level).hasRoom(cell)) return false;
        if (!Overlays.holds(level, planned) || Overlays.obstructed(level, planned)) return false;
        int id = allocateId(level, cell);
        if (id == -1) return false;
        Overlay blank = new Overlay(id, Blocks.AIR.defaultBlockState(), offset, null);
        Plan plan = Plan.overlay(level, cell, new Decision(Kind.OVERLAY, cell, offset, state, null), blank);
        Scope.run(Scope.PLAN, plan, () -> OverlayContext.run(level, cell, blank, placing));
        if (!plan.isCommitted()) return false;
        OffgridLevel.of(level).sync(cell);
        Overlays.schedulePromotion(level, cell);

        return true;
    }

    public static int clientId() {
        return nextClientId--;
    }

    public static int allocateId(Level level, BlockPos cell) {
        if (level.isClientSide()) return clientId();
        OffgridChunk data = OffgridLevel.of(level).getOrCreateData(cell);
        return data == null ? -1 : data.allocateId();
    }

    @Nullable
    public static Plan active() {
        return Scope.get(Scope.PLAN);
    }

    public static boolean isPlacing(Level level, BlockPos pos) {
        Plan plan = active();
        return plan != null && plan.getLevel() == level && plan.getCell().equals(pos);
    }

    public static boolean commit(Level level, BlockPos host, Overlay overlay, BlockState state) {
        Plan plan = Scope.get(Scope.PLAN);
        if (plan == null) return false;
        if (plan.getBlank() != overlay) return false;
        if (!plan.getCell().equals(host)) return false;
        if (plan.isCommitted()) return false;
        Vec3 offset = overlay.getOffset();
        OffgridLevel offgrid = OffgridLevel.of(level);
        BlockState hostState = offgrid.getRealState(host);
        if (Blocklogging.isFreeStanding(state, offset) && Blocklogging.isBlockloggable(hostState)) {
            state = Connections.straight(state);
            if (Blocklogging.of(state, hostState) == null) return false;
        }

        if (!Overlays.canOverlay(state) && Blocklogging.at(level, host, state, offset) == null) return false;
        if (!OverlayFluids.holds(state, overlay.getState().getFluidState()) && OverlayFluids.washesAway(state)) return false;
        if (!offgrid.hasRoom(host)) return false;
        if (!Overlays.holds(level, new Occupant(host, state, offset, overlay))) return false;
        if (Overlays.obstructed(level, new Occupant(host, state, offset, overlay))) return false;
        BlockState previous = overlay.getState();
        overlay.setState(state);
        overlay.materialize(level, host);
        plan.markCommitted();
        offgrid.update(host, cell -> cell.with(overlay));
        BlockStates.placed(state, level, host, previous);

        if (level instanceof ServerLevel serverLevel) {
            serverLevel.updateNeighborsAt(host, state.getBlock());
            Overlays.release(serverLevel, host, Occupant.of(host, overlay).outline(level));

            if (Blocklogging.canBlocklog(state)) {
                Connections.update(serverLevel, host);
            }
        }

        return true;
    }

    public static boolean staysPut(BlockState state, LevelReader reader, BlockPos pos, BlockPos changed) {
        if (reader instanceof Level level && Pieces.lostOther(level, Occupant.real(pos, state, Vec3.ZERO), changed)) return false;
        return assistSurvival(state, reader, pos);
    }

    public static boolean assistSurvival(BlockState state, LevelReader reader, BlockPos pos) {
        if (Growth.covers(state) && Growth.flatTop(reader.getBlockState(pos.below())) > 0) return true;
        if (Scope.get(Scope.RESTORING).contains(pos)) return true;
        if (!(reader instanceof Level level)) return false;
        if (Detection.isRooted(state) && !Detection.needsOnlyAFace(state)) return false;
        if (!Overlays.canOffset(state) && !Overlays.canOverlay(state) && !Layers.isLayer(state)) return false;
        Plan plan = Scope.get(Scope.PLAN);
        if (plan != null && plan.getLevel() == level && plan.getCell().equals(pos)) {
            return switch (plan.getKind()) {
                case UNASSISTED -> false;
                case PROBE -> Support.heldFrom(state, plan.getFace().getOpposite()) && supportsFace(level, pos.relative(plan.getFace().getOpposite()), plan.getFace());
                case OFFSET -> plan.isFor(state) && Overlays.holds(level, Occupant.real(pos, state, plan.getOffset()));
                case OVERLAY -> plan.isFor(state) && Overlays.holds(level, Occupant.planned(pos, state, plan.getOffset()));
            };
        }

        OverlayContext.Frame frame = OverlayContext.at(level, pos);
        if (frame != null) {
            Overlay overlay = frame.getOverlay();
            return overlay != null && Overlays.holds(level, new Occupant(pos, state, overlay.getOffset(), overlay));
        }

        Vec3 offset = Offsets.of(level, pos, state);
        if (offset != null) return Overlays.holds(level, Occupant.real(pos, state, offset)) || Overlays.willSettle(level, Occupant.real(pos, state, offset));
        return Overlays.canOffset(state) && !Layers.isLayer(state) && OffgridSettings.of(level).offsetting() && Overlays.holds(level, Occupant.real(pos, state, Vec3.ZERO));
    }

    public static boolean holdsPlaced(BlockGetter getter, BlockPos pos, Direction face) {
        Plan plan = active();
        if (plan == null || plan.getLevel() != getter || !plan.getCell().equals(pos.relative(face))) return false;

        return switch (plan.getKind()) {
            case PROBE -> plan.getFace() == face && supportsFace(plan.getLevel(), pos, face);
            case OFFSET -> plan.getState() != null && Support.heldFrom(plan.getState(), face.getOpposite()) && Overlays.holds(plan.getLevel(), Occupant.real(plan.getCell(), plan.getState(), plan.getOffset()));
            default -> false;
        };
    }

    private static boolean supportsFace(Level level, BlockPos support, Direction face) {
        if (!level.hasChunkAt(support)) return false;
        OffgridLevel offgrid = OffgridLevel.of(level);
        BlockState state = offgrid.getRealState(support);
        if (!state.isAir() && !state.canBeReplaced() && !state.getBlockSupportShape(level, support).isEmpty()) return true;
        return offgrid.hasOverlays(support);
    }

    private static FluidState source(FluidState fluid) {
        if (fluid.isEmpty() || fluid.isSource() || !(fluid.getType() instanceof FlowingFluid flowing)) return fluid;
        return flowing.getSource(false);
    }

    private static InteractionResult fail(BlockPlaceContext context) {
        if (context.getPlayer() instanceof ServerPlayer player) {
            player.containerMenu.sendAllDataToRemote();
        }

        return InteractionResult.FAIL;
    }

    public static <T> T unassisted(Level level, BlockPos pos, Supplier<T> action) {
        return within(Plan.unassisted(level, pos), action);
    }

    private static <T> T within(Plan plan, Supplier<T> action) {
        return Scope.with(Scope.PLAN, plan, action);
    }

    @Nullable
    public static BlockState planned(BlockPlaceContext context) {
        Plan plan = Scope.get(Scope.PLAN);
        return plan != null && plan.isSharing() && plan.getLevel() == context.getLevel() && plan.getCell().equals(context.getClickedPos()) ? plan.getState() : null;
    }

    public static class CellPlaceContext extends BlockPlaceContext {

        private CellPlaceContext(BlockPlaceContext context, BlockPos cell) {
            super(context.getLevel(), context.getPlayer(), context.getHand(), context.getItemInHand(), new BlockHitResult(context.getClickLocation(), context.getClickedFace(), context.replacingClickedOnBlock() ? cell : cell.relative(context.getClickedFace().getOpposite()), context.isInside()));
            this.replaceClicked = context.replacingClickedOnBlock();
        }

        private CellPlaceContext(BlockPlaceContext context, BlockHitResult hit) {
            super(context.getLevel(), context.getPlayer(), context.getHand(), context.getItemInHand(), hit);
        }
    }

    public static class SharedPlaceContext extends CellPlaceContext {

        private SharedPlaceContext(BlockPlaceContext context, BlockPos cell) {
            super(context, cell);
        }

        @Override
        public boolean canPlace() {
            return true;
        }
    }

    public enum Kind {
        VANILLA,
        PLAIN,
        FAIL,
        ADD,
        OFFSET,
        OVERLAY
    }

    public record Decision(Kind kind, BlockPos cell, Vec3 offset, BlockState state, @Nullable Occupant pile) {

        private static final Decision VANILLA_DECISION = new Decision(Kind.VANILLA, BlockPos.ZERO, Vec3.ZERO, Blocks.AIR.defaultBlockState(), null);
        private static final Decision PLAIN_DECISION = new Decision(Kind.PLAIN, BlockPos.ZERO, Vec3.ZERO, Blocks.AIR.defaultBlockState(), null);
        private static final Decision UNHELD_DECISION = new Decision(Kind.FAIL, BlockPos.ZERO, Vec3.ZERO, Blocks.AIR.defaultBlockState(), null);
        private static final Decision FAIL_DECISION = new Decision(Kind.FAIL, BlockPos.ZERO, Vec3.ZERO, Blocks.AIR.defaultBlockState(), null);
    }

    public enum PlanKind {
        UNASSISTED,
        PROBE,
        OFFSET,
        OVERLAY
    }

    public static class Plan {

        private final PlanKind kind;
        private final Level level;
        private final BlockPos cell;
        private final Vec3 offset;
        private final Direction face;
        @Nullable
        private final Overlay blank;
        private final boolean sharing;
        @Nullable
        private final BlockState state;

        private boolean committed;

        private Plan(PlanKind kind, Level level, BlockPos cell, Vec3 offset, Direction face, @Nullable Overlay blank, boolean sharing, @Nullable BlockState state) {
            this.kind = kind;
            this.level = level;
            this.cell = cell.immutable();
            this.offset = offset;
            this.face = face;
            this.blank = blank;
            this.sharing = sharing;
            this.state = state;
        }

        private static Plan unassisted(Level level, BlockPos cell) {
            return new Plan(PlanKind.UNASSISTED, level, cell, Vec3.ZERO, Direction.DOWN, null, false, null);
        }

        private static Plan probe(Level level, BlockPos cell, Direction face) {
            return new Plan(PlanKind.PROBE, level, cell, Vec3.ZERO, face, null, false, null);
        }

        private static Plan offset(Level level, BlockPos cell, Decision decision, boolean sharing) {
            return new Plan(PlanKind.OFFSET, level, cell, decision.offset(), Direction.DOWN, null, sharing, decision.state());
        }

        private static Plan overlay(Level level, BlockPos cell, Decision decision, Overlay blank) {
            return new Plan(PlanKind.OVERLAY, level, cell, blank.getOffset(), Direction.DOWN, blank, false, decision.state());
        }

        public PlanKind getKind() {
            return this.kind;
        }

        public Level getLevel() {
            return this.level;
        }

        public BlockPos getCell() {
            return this.cell;
        }

        public Vec3 getOffset() {
            return this.offset;
        }

        public Direction getFace() {
            return this.face;
        }

        @Nullable
        public Overlay getBlank() {
            return this.blank;
        }

        private boolean isFor(BlockState other) {
            return this.state != null && Support.direction(other) == Support.direction(this.state);
        }

        @Nullable
        public BlockState getState() {
            return this.state;
        }

        public boolean isSharing() {
            return this.sharing;
        }

        public boolean isCommitted() {
            return this.committed;
        }

        public void markCommitted() {
            this.committed = true;
        }
    }
}
