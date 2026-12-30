package dev.tazer.offgrid.world;

import dev.tazer.offgrid.OffgridTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class Support {

    public static final double EPSILON = 1.0E-4;

    public static Direction direction(BlockState state) {
        Direction side = Detection.side(state);
        if (side != null) return side;

        if (state.hasProperty(BlockStateProperties.ATTACH_FACE)) {
            return switch (state.getValue(BlockStateProperties.ATTACH_FACE)) {
                case FLOOR -> Direction.DOWN;
                case CEILING -> Direction.UP;
                case WALL -> state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite() : Direction.DOWN;
            };
        }

        if (state.hasProperty(BlockStateProperties.HANGING) && state.getValue(BlockStateProperties.HANGING)) return Direction.UP;

        if (state.hasProperty(BlockStateProperties.HALF) && state.getValue(BlockStateProperties.HALF) == Half.TOP) return Direction.UP;

        if (state.is(OffgridTags.HANGS_FROM_CEILING)) return Direction.UP;

        if (state.is(OffgridTags.FACING_ATTACHING)) {
            if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
            if (state.hasProperty(BlockStateProperties.FACING)) return state.getValue(BlockStateProperties.FACING).getOpposite();
        }

        if (state.getBlock() instanceof CeilingHangingSignBlock) return Direction.UP;
        return Direction.DOWN;
    }

    public static boolean heldFrom(BlockState state, Direction support) {
        if (Blocklogging.isAxial(state)) return state.getValue(BlockStateProperties.AXIS) == support.getAxis();
        return direction(state) == support;
    }

    public static List<Direction> supports(BlockState state) {
        if (!Blocklogging.isAxial(state)) return List.of(direction(state));
        Direction.Axis axis = state.getValue(BlockStateProperties.AXIS);
        return List.of(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE), Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE));
    }

    public static BlockState closed(BlockState state) {
        if (!state.hasProperty(BlockStateProperties.OPEN)) return state;
        BlockState closed = state.setValue(BlockStateProperties.OPEN, false);
        VoxelShape open = OverlayShapes.still(state.setValue(BlockStateProperties.OPEN, true));
        if (!OverlayShapes.isSame(OverlayShapes.still(closed), open)) return closed;

        for (Property<?> property : state.getProperties()) {
            BlockState usual = reset(closed, property);
            if (!OverlayShapes.isSame(OverlayShapes.still(usual), open) && OverlayShapes.isSame(OverlayShapes.still(usual.setValue(BlockStateProperties.OPEN, true)), open)) return usual;
        }

        return closed;
    }

    private static <T extends Comparable<T>> BlockState reset(BlockState state, Property<T> property) {
        return state.setValue(property, state.getBlock().defaultBlockState().getValue(property));
    }

    public static boolean holds(Level level, Occupant occupant) {
        Occupant block = occupant.closed();
        if (Layers.isOnStep(level, block)) return Math.abs(Layers.floorOn(level, block.pos(), block) - block.offset().y) <= EPSILON;
        if (!Overlays.isZero(block.offset())) return isReproducible(level, block);
        if (Blocklogging.canBlocklog(block.state()) || block.state().hasProperty(BlockStateProperties.HALF)) return true;

        for (Direction support : supports(block.state())) {
            Contact contact = contact(level, block, support);
            if (contact == null) return true;
            if (level.hasChunkAt(contact.cell()) && holdsAgainst(level, block, contact.cell(), support)) return true;
        }

        return false;
    }

    private static boolean isReproducible(Level level, Occupant block) {
        for (Direction support : supports(block.state())) {
            if (isReproducible(level, block, support)) return true;
        }

        return false;
    }

    private static boolean isReproducible(Level level, Occupant block, Direction support) {
        Occupant link = block;

        for (int i = 0; i < 256; i++) {
            Contact contact = contact(level, link, support);
            if (contact == null || !level.hasChunkAt(contact.cell())) return true;
            if (!reproduces(level, link, contact, support)) return false;
            Occupant next = continuation(level, link, contact.cell());
            if (next == null) return true;
            link = next;
        }

        return false;
    }

    private static boolean reproduces(Level level, Occupant block, Contact contact, Direction support) {
        Direction face = support.getOpposite();
        BlockPos source = contact.cell();
        Surfaces.Surface surface = Surfaces.surfaceAt(level, source, face, contact.location(), block);
        BlockPos placed = source.relative(face);
        Spot answer = Surfaces.spotFor(level, source, face, contact.location(), block.state(), block);
        if (answer != null && matches(block, block.pos(), answer.from(block.pos()), contact, support)) return true;

        for (Vec3 spot : Surfaces.spots(level, source, face, contact.location(), block.state(), surface)) {
            if (matches(block, placed, spot, contact, support)) return true;
            if (matches(block, placed, snap(level, block, placed, spot, source, support), contact, support)) return true;
        }

        Vec3 current = new Vec3(block.pos().getX() - placed.getX() + block.offset().x, block.pos().getY() - placed.getY() + block.offset().y, block.pos().getZ() - placed.getZ() + block.offset().z);
        Vec3 resting = Surfaces.restingFor(level, source, face, contact.location(), block.state(), surface, current);
        if (resting == null) return false;
        return matches(block, placed, resting, contact, support) || matches(block, placed, snap(level, block, placed, resting, source, support), contact, support);
    }

    private static boolean matches(Occupant block, BlockPos placed, Vec3 expected, Contact contact, Direction support) {
        double[] wanted = {placed.getX() + expected.x, placed.getY() + expected.y, placed.getZ() + expected.z};
        double[] actual = {block.pos().getX() + block.offset().x, block.pos().getY() + block.offset().y, block.pos().getZ() + block.offset().z};
        Direction.Axis along = Blocklogging.isAxial(block.state()) ? block.state().getValue(BlockStateProperties.AXIS) : null;

        for (Direction.Axis axis : Direction.Axis.values()) {
            if (axis != along && Math.abs(wanted[axis.ordinal()] - actual[axis.ordinal()]) > EPSILON) return false;
        }

        if (along == null) return true;
        AABB footprint = OverlayShapes.of(block.state(), Vec3.ZERO).bounds();
        double end = support.getAxisDirection().getStep() < 0 ? footprint.min(along) : footprint.max(along);
        double reached = wanted[along.ordinal()] + end;
        return Math.abs(reached - along.choose(contact.location().x, contact.location().y, contact.location().z)) <= EPSILON;
    }

    @Nullable
    private static Occupant continuation(Level level, Occupant link, BlockPos source) {
        if (!Blocklogging.isAxial(link.state())) return null;
        Direction.Axis axis = link.state().getValue(BlockStateProperties.AXIS);

        OffgridLevel offgrid = OffgridLevel.of(level);
        for (Overlay overlay : offgrid.getOverlays(source)) {
            Occupant next = Occupant.of(source, overlay);
            if (overlay != link.overlay() && links(link, next, axis)) return next;
        }

        if (link.isReal() && source.equals(link.pos())) return null;
        BlockState real = offgrid.getRealState(source);
        Vec3 offset = Offsets.of(level, source, real);
        if (offset == null) return null;
        Occupant next = Occupant.real(source, real, offset);
        return links(link, next, axis) ? next : null;
    }

    private static boolean links(Occupant link, Occupant next, Direction.Axis axis) {
        if (!Blocklogging.isAxial(next.state())) return false;
        if (next.state().getValue(BlockStateProperties.AXIS) != axis) return false;
        if (Overlays.isZero(next.offset())) return false;

        for (Direction.Axis other : Direction.Axis.values()) {
            if (other == axis) {
                continue;
            }

            double mine = other.choose(link.pos().getX(), link.pos().getY(), link.pos().getZ()) + other.choose(link.offset().x, link.offset().y, link.offset().z);
            double theirs = other.choose(next.pos().getX(), next.pos().getY(), next.pos().getZ()) + other.choose(next.offset().x, next.offset().y, next.offset().z);
            if (Math.abs(mine - theirs) > EPSILON) return false;
        }

        return true;
    }

    public static boolean dependsOn(Level level, Occupant block, BlockPos changed) {
        for (Contact contact : contacts(level, block)) {
            if (contact.cell().equals(changed)) return true;
        }

        return false;
    }

    public static List<Contact> contacts(Level level, Occupant block) {
        List<Contact> contacts = new ArrayList<>(2);

        for (Direction support : supports(block.state())) {
            Contact contact = contact(level, block, support);
            if (contact != null) {
                contacts.add(contact);
            }
        }

        return contacts;
    }

    @Nullable
    public static Contact contact(Level level, Occupant block, Direction support) {
        VoxelShape shape = block.outline(level);
        if (shape.isEmpty()) return null;
        BlockPos pos = block.pos();
        AABB bounds = shape.bounds();
        Direction.Axis axis = support.getAxis();
        int step = support.getAxisDirection().getStep();
        double plane = step < 0 ? bounds.min(axis) : bounds.max(axis);
        if (!Blocklogging.isAxial(block.state())) {
            plane = edge(block, support);
        }

        BlockPos cell = pos.relative(axis, (int) Math.floor(plane + step * EPSILON));
        double[] centre = {(bounds.minX + bounds.maxX) * 0.5, (bounds.minY + bounds.maxY) * 0.5, (bounds.minZ + bounds.maxZ) * 0.5};
        centre[axis.ordinal()] = plane;

        return new Contact(cell, new Vec3(pos.getX() + centre[0], pos.getY() + centre[1], pos.getZ() + centre[2]));
    }

    private static double edge(Occupant block, Direction support) {
        return support.getAxis().choose(block.offset().x, block.offset().y, block.offset().z) + (support.getAxisDirection().getStep() < 0 ? 0 : 1);
    }

    private static boolean holdsAgainst(Level level, Occupant block, BlockPos source, Direction support) {
        VoxelShape shape = block.outline(level);
        if (shape.isEmpty()) return true;
        BlockPos pos = block.pos();
        AABB bounds = shape.bounds().move(pos.getX() - source.getX(), pos.getY() - source.getY(), pos.getZ() - source.getZ());
        Direction.Axis axis = support.getAxis();
        double contact = Blocklogging.isAxial(block.state()) ? support.getAxisDirection().getStep() < 0 ? bounds.min(axis) : bounds.max(axis) : edge(block, support) + axis.choose(pos.getX() - source.getX(), pos.getY() - source.getY(), pos.getZ() - source.getZ());

        for (AABB face : faces(level, block, source, support, contact)) {
            if (holdsCentre(face, bounds, axis)) return true;
        }

        return false;
    }

    private static Vec3 snap(Level level, Occupant block, BlockPos placed, Vec3 offset, BlockPos source, Direction support) {
        VoxelShape shape = OverlayShapes.still(block.state());
        if (shape.isEmpty()) return offset;
        AABB bounds = shape.bounds().move(offset.x + placed.getX() - source.getX(), offset.y + placed.getY() - source.getY(), offset.z + placed.getZ() - source.getZ());
        Direction.Axis axis = support.getAxis();

        for (AABB face : faces(level, block, source, support, support.getAxisDirection().getStep() < 0 ? bounds.min(axis) : bounds.max(axis))) {
            if (!holdsCentre(face, bounds, axis)) {
                continue;
            }

            double[] shift = new double[3];

            for (Direction.Axis lateral : Direction.Axis.values()) {
                if (lateral == axis) {
                    continue;
                }

                double width = face.max(lateral) - face.min(lateral);
                double footprint = bounds.max(lateral) - bounds.min(lateral);
                if (width < footprint - EPSILON) {
                    shift[lateral.ordinal()] = (face.min(lateral) + face.max(lateral) - bounds.min(lateral) - bounds.max(lateral)) * 0.5;
                }
            }

            return offset.add(shift[0], shift[1], shift[2]);
        }

        return offset;
    }

    private static List<AABB> faces(Level level, Occupant block, BlockPos source, Direction support, double contact) {
        Direction.Axis axis = support.getAxis();
        int step = support.getAxisDirection().getStep();
        VoxelShape supportShape = Surfaces.surfaceAt(level, source, block).support();
        boolean boundary = Math.abs(contact) <= EPSILON || Math.abs(contact - 1) <= EPSILON;
        List<AABB> faces = new ArrayList<>();

        for (AABB box : supportShape.toAabbs()) {
            double plane = step < 0 ? box.max(axis) : box.min(axis);
            boolean through = boundary && box.min(axis) < contact - EPSILON && box.max(axis) > contact + EPSILON;
            if (Math.abs(plane - contact) <= EPSILON || through) {
                faces.add(box);
            }
        }

        boolean merged = true;
        while (merged) {
            merged = mergeAdjacent(faces, axis);
        }

        return faces;
    }

    private static boolean mergeAdjacent(List<AABB> faces, Direction.Axis axis) {
        for (int first = 0; first < faces.size(); first++) {
            for (int second = first + 1; second < faces.size(); second++) {
                AABB joined = join(faces.get(first), faces.get(second), axis);
                if (joined != null) {
                    faces.set(first, joined);
                    faces.remove(second);
                    return true;
                }
            }
        }

        return false;
    }

    @Nullable
    private static AABB join(AABB first, AABB second, Direction.Axis axis) {
        for (Direction.Axis along : Direction.Axis.values()) {
            if (along == axis) {
                continue;
            }

            Direction.Axis across = remaining(axis, along);
            boolean sameSpan = Math.abs(first.min(across) - second.min(across)) <= EPSILON && Math.abs(first.max(across) - second.max(across)) <= EPSILON;
            boolean touching = first.max(along) >= second.min(along) - EPSILON && second.max(along) >= first.min(along) - EPSILON;
            if (sameSpan && touching) return first.minmax(second);
        }

        return null;
    }

    private static Direction.Axis remaining(Direction.Axis first, Direction.Axis second) {
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (axis != first && axis != second) return axis;
        }

        return first;
    }

    private static boolean holdsCentre(AABB face, AABB bounds, Direction.Axis axis) {
        for (Direction.Axis lateral : Direction.Axis.values()) {
            if (lateral == axis) {
                continue;
            }

            double centre = (bounds.min(lateral) + bounds.max(lateral)) * 0.5;
            if (centre < face.min(lateral) - EPSILON || centre > face.max(lateral) + EPSILON) return false;
        }

        return true;
    }

    public record Contact(BlockPos cell, Vec3 location) {
    }
}
