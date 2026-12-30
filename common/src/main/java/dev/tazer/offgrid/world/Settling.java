package dev.tazer.offgrid.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class Settling {

    @Nullable
    public static Vec3 rest(Level level, Occupant block) {
        return OverlayContext.outside(() -> restInWorld(level, block.closed()));
    }

    @Nullable
    private static Vec3 restInWorld(Level level, Occupant block) {
        if (Layers.isOnStep(level, block)) return Support.holds(level, block) ? block.offset() : new Vec3(0, Layers.floorOn(level, block.pos(), block), 0);

        for (Direction support : Support.supports(block.state())) {
            Support.Contact contact = Support.contact(level, block, support);
            if (contact == null || !level.hasChunkAt(contact.cell())) return block.offset();
            Vec3 location = Surfaces.nearestOn(level, contact.cell(), support.getOpposite(), contact.location(), block);
            Spot spot = Surfaces.spotFor(level, contact.cell(), support.getOpposite(), location, block.state(), block);
            if (spot != null && isLevel(spot.from(block.pos()), block.offset(), support.getAxis())) return spot.from(block.pos());
        }

        for (Occupant blocker : Overlays.blockers(level, block, block.filled(level), block, false)) {
            if (!Overlays.cuts(block, blocker)) return null;
        }

        return Support.holds(level, block) ? block.offset() : null;
    }

    @Nullable
    public static Vec3 restOf(Level level, BlockPos cell, BlockState state, Vec3 offset) {
        if (!Overlays.isSitter(state) || !Overlays.canOffset(state)) return offset;
        Vec3 rest = offset;

        for (int i = 0; i < 4 && rest != null; i++) {
            Vec3 next = rest(level, Occupant.planned(cell, state, rest));
            if (rest.equals(next)) return rest;
            rest = next;
        }

        return rest;
    }

    private static boolean isLevel(Vec3 first, Vec3 second, Direction.Axis axis) {
        return Math.abs(axis.choose(first.x, first.y, first.z) - axis.choose(second.x, second.y, second.z)) <= Support.EPSILON;
    }

    public static void settle(ServerLevel level, Occupant settling) {
        settle(level, settling, List.of());
    }

    private static void settle(ServerLevel level, Occupant settling, List<Occupant> moving) {
        Occupant block = Pieces.first(level, settling);
        Vec3 rest = rest(level, block);
        if (rest == null) {
            destroy(level, block);
            return;
        }

        if (rest.equals(block.offset())) return;
        List<Occupant> carried = new ArrayList<>();
        carried.add(block);
        Occupant second = Pieces.placedOther(level, block);
        if (second != null) {
            carried.add(second);
        }

        carried.addAll(Pieces.restOfColumn(level, block));
        gatherAbove(level, carried);
        Vec3 shift = rest.subtract(block.offset());
        if (shift.horizontalDistanceSqr() > 0 && !Pieces.isFixed(block.state())) {
            carried.removeIf(other -> Pieces.isFixed(other.state()));
        }

        Occupant rested = block.at(rest);

        for (Occupant other : moving) {
            if (!includes(carried, other) && Overlays.overlap(rested.filled(level), other.filled(level, block.pos()))) {
                destroy(level, block);

                if (!other.state().is(block.state().getBlock())) {
                    destroy(level, other);
                }

                return;
            }
        }

        List<Occupant> ahead = new ArrayList<>(moving);
        ahead.add(rested);

        for (Occupant other : Overlays.blockers(level, block, rested.filled(level), block, true)) {
            if (carried.contains(other) || !isThere(level, other) || includes(ahead, Pieces.first(level, other))) {
                continue;
            }

            Vec3 otherRest = rest(level, other);
            if (otherRest != null && !otherRest.equals(other.offset())) {
                settle(level, other, ahead);
                if (!isThere(level, block)) return;
                continue;
            }

            destroy(level, block);
            return;
        }

        SurfaceMounts.carry(level, carried, shift);

        for (Occupant moved : carried) {
            if (isThere(level, moved)) {
                VoxelShape outline = moved.outline(level);
                move(level, moved, moved.offset().add(shift));
                Overlays.release(level, moved.pos(), outline);
            }
        }
    }

    private static boolean includes(List<Occupant> blocks, Occupant block) {
        for (Occupant other : blocks) {
            if (other.isSame(block)) return true;
        }

        return false;
    }

    public static void gatherAbove(Level level, List<Occupant> carried) {
        for (int i = 0; i < carried.size(); i++) {
            Occupant carrier = carried.get(i);

            for (Direction direction : Direction.values()) {
                for (Occupant other : Occupant.in(level, carrier.pos().relative(direction))) {
                    addResting(level, carried, carrier, other);
                }
            }

            for (Occupant other : Occupant.in(level, carrier.pos())) {
                addResting(level, carried, carrier, other);
            }
        }

        for (int i = carried.size() - 1; i > 0; i--) {
            if (standsWithout(level, carried.get(i), carried)) {
                carried.remove(i);
                i = carried.size();
            }
        }
    }

    private static boolean standsWithout(Level level, Occupant block, List<Occupant> carriers) {
        if (carriers.contains(Pieces.placedOther(level, block))) return false;

        for (Support.Contact contact : Overlays.contacts(level, block)) {
            for (Occupant other : Occupant.in(level, contact.cell())) {
                if (!carriers.contains(other) && restsOn(level, block, other)) return true;
            }
        }

        return false;
    }

    private static void addResting(Level level, List<Occupant> carried, Occupant carrier, Occupant other) {
        if (!Overlays.isSitter(other.state()) || !Overlays.canOffset(other.state()) || carried.contains(other)) return;

        if (restsOn(level, other.closed(), carrier) && !restsOn(level, carrier.closed(), other.closed())) {
            carried.add(other);
        }
    }

    public static boolean restsOn(Level level, Occupant block, Occupant carrier) {
        for (Support.Contact contact : Overlays.contacts(level, block)) {
            for (AABB box : carrier.support(level, BlockPos.ZERO).toAabbs()) {
                if (box.inflate(Support.EPSILON).contains(contact.location())) return true;
            }
        }

        return false;
    }

    private static boolean isThere(ServerLevel level, Occupant block) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (block.overlay() != null) return offgrid.contains(block.pos(), block.overlay());
        return offgrid.getRealState(block.pos()).is(block.state().getBlock());
    }

    private static void destroy(ServerLevel level, Occupant block) {
        if (block.overlay() != null) {
            Overlay overlay = OffgridLevel.of(level).getOverlay(block.pos(), block.overlay().getId());
            if (overlay != null) {
                Overlays.destroy(level, block.pos(), overlay);
            }
        } else if (isThere(level, block)) {
            level.destroyBlock(block.pos(), true);
        }
    }

    private static void move(ServerLevel level, Occupant block, Vec3 offset) {
        Overlay overlay = block.overlay();
        if (overlay == null) {
            Offsets.set(level, block.pos(), offset);
            level.updateNeighborsAt(block.pos(), block.state().getBlock());
            Signals.updateRelocated(level, block.pos(), block.state(), Offsets.movedIntoSupport(block.state(), block.offset()) ? block.offset() : offset);
            return;
        }

        Overlay moved = new Overlay(overlay.getId(), overlay.getState(), offset, overlay.saveBlockEntity());
        overlay.discardBlockEntity();
        moved.materialize(level, block.pos());
        OffgridLevel.of(level).update(block.pos(), cell -> cell.without(overlay).with(moved));
        level.updateNeighborsAt(block.pos(), block.state().getBlock());
    }

    public static boolean isCarried(BlockState state) {
        return Overlays.isSitter(state) && Overlays.canOffset(state) && Overlays.canShare(state);
    }

    public static void transfer(ServerLevel level, Occupant block, BlockPos to) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (!isThere(level, block) || !offgrid.hasRoom(to)) return;
        int id = Placement.allocateId(level, to);
        if (id == -1) return;
        BlockPos from = block.pos();
        Vec3 offset = block.offset().add(from.getX() - to.getX(), from.getY() - to.getY(), from.getZ() - to.getZ());
        Overlay overlay = block.overlay();
        CompoundTag tag = overlay == null ? BlockEntities.saveAt(level, from) : overlay.saveBlockEntity();

        if (overlay == null) {
            level.removeBlockEntity(from);
            level.setBlock(from, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_MOVE_BY_PISTON);
        } else {
            overlay.discardBlockEntity();
            offgrid.update(from, cell -> cell.without(overlay));
        }

        Overlay moved = new Overlay(id, block.state(), offset, tag);
        moved.materialize(level, to);
        offgrid.update(to, cell -> cell.with(moved));
    }

    public static void returnHome(ServerLevel level, BlockPos pos) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        List<Occupant> standing = new ArrayList<>();

        for (Overlay overlay : offgrid.getOverlays(pos)) {
            Occupant block = Occupant.of(pos, overlay);
            Spot home = isCarried(block.state()) && !Layers.isOnStep(level, block) ? home(level, block) : null;
            if (home != null && !home.cell().equals(pos) && level.hasChunkAt(home.cell())) {
                standing.add(new Occupant(home.cell(), block.state(), home.offset(), overlay));
            }
        }

        standing.sort((first, second) -> first.outranks(second) ? -1 : 1);

        for (Occupant home : standing) {
            Occupant block = Occupant.of(pos, home.overlay());

            if (offgrid.getRealState(home.pos()).isAir()) {
                Overlays.makeReal(level, block, new Spot(home.pos(), home.offset()));
            } else if (Spot.within(home.pos(), home.state(), home.offset()).cell().equals(home.pos())) {
                transfer(level, block, home.pos());
                Signals.refresh(level, home.pos());
            }
        }
    }

    @Nullable
    private static Spot home(ServerLevel level, Occupant block) {
        Direction face = Support.direction(block.state()).getOpposite();
        Support.Contact contact = Support.contact(level, block, face.getOpposite());
        if (contact == null) return null;
        BlockPos placed = contact.cell().relative(face);
        BlockPos pos = block.pos();
        return Spot.on(contact.cell(), face, block.offset().add(pos.getX() - placed.getX(), pos.getY() - placed.getY(), pos.getZ() - placed.getZ()));
    }
}
