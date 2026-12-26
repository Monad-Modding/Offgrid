package dev.tazer.offgrid.world;

import dev.tazer.offgrid.OffgridSettings;
import dev.tazer.offgrid.OffgridTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class Layers {

    public static boolean isLayer(BlockState state) {
        if (state.is(OffgridTags.NEVER_OFFGRID)) return false;
        return state.is(OffgridTags.LAYERS) || state.getBlock() instanceof CarpetBlock && OffgridSettings.detects() && Detection.isHeld(state);
    }

    public static boolean isHost(BlockState host) {
        return !host.isAir() && !isLayer(host) && !host.canBeReplaced() && !(host.getBlock() instanceof LiquidBlock) && !host.is(Blocks.MOVING_PISTON);
    }

    public static boolean sinks(BlockState state) {
        return isLayer(state) && state.hasProperty(BlockStateProperties.LAYERS);
    }

    public static boolean yields(BlockState layer, BlockPlaceContext context) {
        if (!isLayer(layer) || OverlayContext.current() != null) return false;
        if (context.replacingClickedOnBlock() && context.getClickedFace() != Direction.UP) return false;
        if (context.getItemInHand().getItem() instanceof BlockItem item) {
            return OffgridSettings.of(context.getLevel()).allowsLayering() && standsIn(layer, item.getBlock().defaultBlockState());
        }

        return false;
    }

    private static boolean standsOn(BlockState placing, BlockState layer) {
        if (!Detection.isRooted(placing) || Detection.needsOnlyAFace(placing)) return true;
        return Detection.standsOn(placing, Direction.DOWN, layer);
    }

    private static boolean standsIn(BlockState layer, BlockState placing) {
        if (!sinks(layer) && Overlays.isSitter(placing) && standsOn(placing, layer)) return false;
        return isHost(placing) && !Block.isShapeFullBlock(OverlayShapes.still(layer)) && Blocklogging.of(layer, placing) != null;
    }

    public static boolean passes(BlockState placing, Occupant under) {
        if (!sinks(placing)) return !under.isReal() && sinks(under.state()) && standsIn(under.state(), placing);
        return isHost(under.state()) && !sheltered(OverlayShapes.of(under.state(), under.offset()));
    }

    @Nullable
    public static Support.Contact landing(Level level, BlockState layer, Occupant from) {
        Occupant under = from;
        Support.Contact contact;

        do {
            contact = Support.contact(level, under, Direction.DOWN);
            if (contact == null || !level.hasChunkAt(contact.cell())) return null;
            contact = Surfaces.fall(level, contact);
            if (contact == null) return null;
            under = Surfaces.topAt(level, contact.cell(), contact.location());
            if (under == null) return null;
        } while (passes(layer, under));

        return contact;
    }

    public static double step(VoxelShape host) {
        double step = 0;
        double[] heights = host.toAabbs().stream().mapToDouble(box -> box.maxY).distinct().sorted().toArray();

        for (double height : heights) {
            if (Shapes.joinIsNotEmpty(Shapes.box(0, step, 0, 1, height, 1), host, BooleanOp.ONLY_FIRST)) return step;
            step = height;
        }

        return 0;
    }

    public static boolean hasStep(VoxelShape host, double height) {
        double step = step(host);
        return step > 0 && height >= step - Support.EPSILON && height < host.max(Direction.Axis.Y) - Support.EPSILON;
    }

    public static double floorOn(Level level, BlockPos pos, @Nullable Occupant self) {
        if (!level.hasChunkAt(pos) || Offsets.at(level, pos) != null) return 0;
        BlockState host = Blocklogging.hostState(level, pos);
        double floor = isHost(host) ? step(OverlayShapes.still(host)) : 0;
        if (floor == 0) return 0;

        for (int i = 0; i < OffgridLevel.of(level).getOverlays(pos).size(); i++) {
            for (Overlay overlay : OffgridLevel.of(level).getOverlays(pos)) {
                boolean below = self == null || overlay != self.overlay() && overlay.getOffset().y < self.offset().y;
                if (below && isLayer(overlay.getState()) && !sinks(overlay.getState()) && Math.abs(overlay.getOffset().y - floor) <= Support.EPSILON) {
                    floor += OverlayShapes.still(overlay.getState()).max(Direction.Axis.Y);
                }
            }
        }

        return floor;
    }

    public static double floorAt(Level level, BlockPos pos, double height) {
        double floor = floorOn(level, pos, null);
        return Math.abs(pos.getY() + floor - height) <= 2 * Support.EPSILON ? floor : 0;
    }

    public static boolean isOnStep(Level level, Occupant layer) {
        return layer.offset().y > Support.EPSILON && isLayer(layer.state()) && Blocklogging.at(level, layer.pos(), layer.state(), layer.offset()) != null;
    }

    @Nullable
    public static Overlay layerIn(Level level, BlockPos pos) {
        for (Overlay overlay : OffgridLevel.of(level).getOverlays(pos)) {
            if (isLayer(overlay.getState()) && Overlays.isZero(overlay.getOffset()) && Blocklogging.at(level, pos, overlay) != null) return overlay;
        }

        return null;
    }

    @Nullable
    public static Overlay snowAt(Level level, BlockPos pos, double bottom) {
        for (Overlay overlay : OffgridLevel.of(level).getOverlays(pos)) {
            if (sinks(overlay.getState()) && Math.abs(pos.getY() + overlay.getOffset().y - bottom) <= Support.EPSILON) return overlay;
        }

        return null;
    }

    @Nullable
    private static Occupant layerOn(Level level, BlockPos pos, double bottom) {
        for (Occupant occupant : Occupant.in(level, pos)) {
            if (!occupant.isReal() && isLayer(occupant.state()) && Math.abs(occupant.pos().getY() + occupant.offset().y - bottom) <= Support.EPSILON) return occupant;
        }

        return null;
    }

    public static BlockState forShape(BlockState asking, BlockGetter getter, BlockPos pos, BlockPos neighbour, BlockState neighbourState) {
        if (!asking.hasProperty(BlockStateProperties.SNOWY) || !neighbour.equals(pos.above())) return neighbourState;
        BlockState layer = layerAt(getter, neighbour);
        return layer != null ? layer : neighbourState;
    }

    @Nullable
    private static BlockState layerAt(BlockGetter getter, BlockPos pos) {
        OffgridLevel offgrid = OffgridLevel.find(getter);
        if (offgrid == null || offgrid.isEmpty()) return null;
        Cell cell = offgrid.getCell(pos);
        if (cell == null || !cell.hasOverlays()) return null;

        for (Overlay overlay : cell.overlays()) {
            if (isLayer(overlay.getState()) && Overlays.isZero(overlay.getOffset()) && Blocklogging.at(getter, pos, overlay) != null) return overlay.getState();
        }

        return null;
    }

    public static void queueUnderside(ServerLevel level, BlockPos host) {
        OffgridLevel.of(level).getTasks().getUndersides().add(host.below().asLong());
    }

    public static void settleUnderside(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.hasProperty(BlockStateProperties.SNOWY)) return;
        BlockState updated = Block.updateFromNeighbourShapes(state, level, pos);
        if (!updated.is(state.getBlock()) || !updated.hasProperty(BlockStateProperties.SNOWY)) return;
        boolean snowy = updated.getValue(BlockStateProperties.SNOWY);
        if (state.getValue(BlockStateProperties.SNOWY) != snowy) {
            level.setBlock(pos, state.setValue(BlockStateProperties.SNOWY, snowy), Block.UPDATE_ALL);
        }
    }

    public static InteractionResult preserving(BlockItem item, BlockPlaceContext context, Supplier<InteractionResult> place) {
        Level level = context.getLevel();
        if (Scope.get(Scope.REPLACED_LAYERS) != null) return place.get();
        if (!OffgridSettings.of(level).allowsLayering()) return place.get();
        if (isLayer(item.getBlock().defaultBlockState())) return place.get();
        List<Replaced> replaced = new ArrayList<>(2);
        InteractionResult result = Scope.with(Scope.REPLACED_LAYERS, replaced, place);
        if (result.consumesAction()) {
            for (Replaced layer : replaced) {
                OverlayContext.runOutside(() -> restore(level, layer));
            }
        }

        return result;
    }

    public static void onReplaced(Level level, BlockPos pos, BlockState previous, BlockState state) {
        List<Replaced> replaced = Scope.get(Scope.REPLACED_LAYERS);
        if (replaced == null || !isLayer(previous) || !isHost(state)) return;
        Vec3 offset = Offsets.at(level, pos);
        replaced.add(new Replaced(level, pos.immutable(), previous, offset == null ? Vec3.ZERO : offset));
    }

    private static void restore(Level level, Replaced replaced) {
        if (replaced.level() != level) return;
        BlockPos pos = replaced.pos();
        BlockState layer = replaced.layer();
        Vec3 offset = replaced.offset();
        OffgridLevel offgrid = OffgridLevel.of(level);
        Occupant restored = Occupant.planned(pos, layer, offset);
        boolean stays = Blocklogging.of(layer, offgrid.getRealState(pos)) != null && layerIn(level, pos) == null && Overlays.holds(level, restored);

        if (level instanceof ServerLevel serverLevel) {
            if (!stays || Overlays.add(serverLevel, pos, layer, offset, null) == null) {
                Block.dropResources(layer, level, pos);
            }
        } else if (stays && offgrid.hasRoom(pos) && !Overlays.obstructed(level, restored)) {
            Overlay predicted = new Overlay(Placement.clientId(), layer, offset, null);
            offgrid.update(pos, cell -> cell.with(predicted));
        }
    }

    public static void snowfall(ServerLevel level, Biome biome, BlockPos top, int maxLayers) {
        if (maxLayers <= 0 || !OffgridSettings.of(level).allowsLayering()) return;
        BlockPos cell = top;
        OffgridLevel offgrid = OffgridLevel.of(level);
        BlockState host = offgrid.getRealState(cell);
        if (!isHost(host)) {
            if (!host.isAir()) return;
            cell = top.below();
            host = offgrid.getRealState(cell);
            if (!isHost(host)) return;
        }

        BlockState snow = Blocks.SNOW.defaultBlockState();
        Vec3 offset = Offsets.at(level, cell);
        Occupant highest = Occupant.real(cell, host, offset == null ? Vec3.ZERO : offset);
        Support.Contact landing = passes(snow, highest) ? landing(level, snow, highest) : null;
        if (landing == null) return;
        BlockPos above = landing.cell().above();
        Overlay cleared = new Overlay(-1, Blocks.AIR.defaultBlockState(), Vec3.ZERO, null);
        if (!OverlayContext.call(level, above, cleared, () -> Placement.unassisted(level, above, () -> biome.shouldSnow(level, above)))) return;

        double height = landing.location().y;
        Spot spot = Spot.within(above, snow, new Vec3(0, height - above.getY(), 0));
        if (Covers.isCovered(offgrid.getRealState(spot.cell()))) return;
        Occupant existing = layerOn(level, spot.cell(), height);
        if (existing == null) {
            if (Overlays.holds(level, Occupant.planned(spot.cell(), snow, spot.offset()))) {
                Overlays.add(level, spot.cell(), snow, spot.offset(), null);
            }

            return;
        }

        BlockState current = existing.state();
        if (!current.is(Blocks.SNOW)) return;
        int layers = current.getValue(SnowLayerBlock.LAYERS);
        if (layers >= Math.min(maxLayers, 8)) return;
        BlockState grown = current.setValue(SnowLayerBlock.LAYERS, layers + 1);
        if (!Overlays.obstructed(level, new Occupant(existing.pos(), grown, existing.offset(), existing.overlay()))) {
            OverlayContext.run(level, existing.pos(), existing.overlay(), () -> level.setBlockAndUpdate(existing.pos(), grown));
        }
    }

    private static boolean sheltered(VoxelShape outline) {
        if (outline.isEmpty()) return false;
        VoxelShape columns = Shapes.empty();

        for (AABB box : outline.toAabbs()) {
            double minX = Math.max(0, box.minX);
            double minZ = Math.max(0, box.minZ);
            double maxX = Math.min(1, box.maxX);
            double maxZ = Math.min(1, box.maxZ);
            if (minX >= maxX || minZ >= maxZ) continue;
            columns = Shapes.or(columns, Shapes.box(minX, 0, minZ, maxX, 1, maxZ));
        }

        return Shapes.join(Shapes.block(), columns, BooleanOp.ONLY_FIRST).isEmpty();
    }

    public record Replaced(Level level, BlockPos pos, BlockState layer, Vec3 offset) {
    }

    public static class HostOutline extends AbstractList<AABB> {

        private final List<AABB> boxes;

        public HostOutline(List<AABB> boxes) {
            this.boxes = List.copyOf(boxes);
        }

        @Override
        public AABB get(int offgrid) {
            return this.boxes.get(offgrid);
        }

        @Override
        public int size() {
            return this.boxes.size();
        }
    }
}
