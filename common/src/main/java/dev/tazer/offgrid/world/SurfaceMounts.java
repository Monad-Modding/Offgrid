package dev.tazer.offgrid.world;

import dev.tazer.offgrid.OffgridSettings;
import dev.tazer.offgrid.OffgridTags;
import dev.tazer.offgrid.compat.portals.ImmersivePortals;
import dev.tazer.offgrid.network.OffgridNetwork;
import dev.tazer.offgrid.network.SurfaceOffsetSync;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
//? if >=26 {
/*import net.minecraft.world.entity.decoration.painting.Painting;
*///?} else {
import net.minecraft.world.entity.decoration.Painting;
//?}

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public class SurfaceMounts {

    public static final String KEY = "offgrid:surface_offset";

    public static <T> T placing(UseOnContext context, Supplier<T> use) {
        return Scope.with(Scope.PLACING, context, use);
    }

    @Nullable
    public static UseOnContext placingContext() {
        return Scope.get(Scope.PLACING);
    }

    public static void mountPlaced(Entity entity) {
        UseOnContext context = Scope.get(Scope.PLACING);
        if (context == null) return;
        if (!(entity instanceof SurfaceMounted mounted)) return;
        //? if >=26 {
        /*if (!entity.typeHolder().is(OffgridTags.SURFACE_ATTACHING)) return;
        *///?} else {
        if (!entity.getType().is(OffgridTags.SURFACE_ATTACHING)) return;
        //?}
        if (!Overlays.isZero(mounted.offgrid$getSurfaceOffset())) return;
        mount(entity, context);
    }

    public static void mount(Entity entity, UseOnContext context) {
        if (entity instanceof SurfaceMounted mounted) {
            if (!OffgridSettings.of(context.getLevel()).surfaceAttaching()) return;

            if (entity instanceof HangingEntity hanging) {
                Scope.with(Scope.MOUNTING, Boolean.TRUE, () -> mountHanging(hanging, mounted, context));
                return;
            }

            mounted.offgrid$setSurfaceOffset(MountSpots.mountOffsetFor(context.getLevel(), context.getClickedPos(), context.getClickedFace(), context.getClickLocation(), entity.getBoundingBox().getCenter()));
        }
    }

    //? if <1.21 {
    /*public static void shift(Entity entity) {
        if (!(entity instanceof SurfaceMounted mounted) || entity.getDirection() == null) return;
        Vec3 offset = mounted.offgrid$getSurfaceOffset();
        if (offset == null || Overlays.isZero(offset)) return;
        entity.setBoundingBox(entity.getBoundingBox().move(offset));
        entity.setPosRaw(entity.getX() + offset.x, entity.getY() + offset.y, entity.getZ() + offset.z);
    }

    *///?}
    public static boolean isMounting() {
        return Scope.get(Scope.MOUNTING);
    }

    public static boolean isMoved(Entity entity) {
        return entity instanceof SurfaceMounted mounted && !Overlays.isZero(mounted.offgrid$getSurfaceOffset());
    }

    public static AABB homeBox(Entity entity) {
        return entity instanceof SurfaceMounted mounted ? entity.getBoundingBox().move(mounted.offgrid$getSurfaceOffset().scale(-1)) : entity.getBoundingBox();
    }

    public static boolean handles(Entity entity) {
        //? if >=26 {
        /*boolean never = entity.typeHolder().is(OffgridTags.NEVER_OFFGRID_ENTITIES);
        *///?} else {
        boolean never = entity.getType().is(OffgridTags.NEVER_OFFGRID_ENTITIES);
        //?}
        return !never && OffgridSettings.of(entity.level()).surfaceAttaching();
    }

    public static boolean survives(HangingEntity entity, BooleanSupplier vanilla) {
        UseOnContext placing = placingContext();
        if (placing != null && !isMounting() && entity.getPos().equals(placing.getClickedPos().relative(placing.getClickedFace())) && handles(entity)) {
            return Scope.with(Scope.MOUNTING, Boolean.TRUE, () -> mountHanging(entity, (SurfaceMounted) entity, placing));
        }

        if (isMoved(entity)) return holds(entity);
        //? if <1.21 {
        /*if (FlatPaintings.isFlat(entity)) return holds(entity);
        *///?}
        return vanilla.getAsBoolean() || handles(entity) && holds(entity);
    }

    private static boolean mountHanging(HangingEntity hanging, SurfaceMounted mounted, UseOnContext context) {
        mounted.offgrid$setSurfaceOffset(Vec3.ZERO);
        MountSpots.Hanging mount = MountSpots.hangingOffsetsFor(context.getLevel(), context.getClickedPos(), context.getClickedFace(), context.getClickLocation(), hanging.getBoundingBox(), hanging instanceof Painting);
        if (mountAt(hanging, mounted, mount.covered())) return true;
        if (Scope.get(Scope.COVERING)) return false;
        return mount.flush() && hanging.survives() || mountAt(hanging, mounted, mount.offsets());
    }

    private static boolean mountAt(HangingEntity hanging, SurfaceMounted mounted, List<Vec3> offsets) {
        for (Vec3 offset : offsets) {
            mounted.offgrid$setSurfaceOffset(offset);

            if (holds(hanging)) return true;
        }

        mounted.offgrid$setSurfaceOffset(Vec3.ZERO);

        return false;
    }

    public static Optional<Painting> chooseCovered(Supplier<Optional<Painting>> choose) {
        Optional<Painting> covered = placingContext() == null ? Optional.empty() : Scope.with(Scope.COVERING, Boolean.TRUE, choose);
        return covered.isPresent() ? covered : choose.get();
    }

    private static boolean holds(HangingEntity entity) {
        Level level = entity.level();
        Direction facing = entity.getDirection();
        AABB box = entity.getBoundingBox();
        if (!hasRoom(level, entity, List.of())) return false;
        if (isBehindMoving(level, facing, box)) return true;
        if (MountSpots.holders(level, facing, box).isEmpty()) return false;
        return !(entity instanceof Painting) || MountSpots.backs(level, facing, box);
    }

    private static boolean hasRoom(Level level, HangingEntity entity, List<BlockPos> leaving) {
        AABB box = entity.getBoundingBox();
        AABB inside = box.deflate(Support.EPSILON);

        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(inside.minX, inside.minY, inside.minZ), BlockPos.containing(inside.maxX, inside.maxY, inside.maxZ))) {
            if (!level.hasChunkAt(pos)) {
                continue;
            }

            for (Occupant occupant : Occupant.in(level, pos.immutable())) {
                if (!leaving.contains(occupant.pos()) && isInTheWay(level, occupant, inside)) return false;
            }
        }

        if (!level.getEntityCollisions(entity, inside).isEmpty()) return false;
        return level.getEntities(entity, box, other -> other instanceof HangingEntity && other.getBoundingBox().intersects(box)).isEmpty();
    }

    private static boolean isInTheWay(Level level, Occupant occupant, AABB box) {
        BlockState state = occupant.state();
        if (state.is(Blocks.MOVING_PISTON) || state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) return false;
        VoxelShape painting = Shapes.create(box.move(-occupant.pos().getX(), -occupant.pos().getY(), -occupant.pos().getZ()));
        VoxelShape outline = occupant.outline(level);
        if (!Shapes.joinIsNotEmpty(painting, outline, BooleanOp.AND)) return false;
        return !Layers.isLayer(state) || !Shapes.joinIsNotEmpty(painting, outline, BooleanOp.ONLY_FIRST);
    }

    private static boolean isBehindMoving(Level level, Direction face, AABB box) {
        AABB behind = box.move(face.getStepX() * -0.5, face.getStepY() * -0.5, face.getStepZ() * -0.5).deflate(Support.EPSILON);

        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(behind.minX, behind.minY, behind.minZ), BlockPos.containing(behind.maxX, behind.maxY, behind.maxZ))) {
            if (level.getBlockState(pos).is(Blocks.MOVING_PISTON)) return true;
        }

        return false;
    }

    public static void recheck(ServerLevel level) {
        LongOpenHashSet changes = OffgridLevel.of(level).getTasks().getMountChanges();
        if (changes.isEmpty()) return;
        LongOpenHashSet changed = new LongOpenHashSet(changes);
        LongOpenHashSet sections = new LongOpenHashSet();
        changes.clear();

        for (long pos : changed) {
            sections.add(SectionPos.blockToSection(pos));
        }

        Set<HangingEntity> mounts = new LinkedHashSet<>();

        for (long section : sections) {
            AABB area = new AABB(SectionPos.of(section).origin()).expandTowards(15, 15, 15).inflate(2);
            mounts.addAll(level.getEntitiesOfClass(HangingEntity.class, area, SurfaceMounts::isMoved));
        }

        for (HangingEntity mount : mounts) {
            if (!mount.isRemoved() && isNear(mount, changed) && !holds(mount) && !slide(level, mount)) {
                drop(level, mount);
            }
        }
    }

    private static boolean isNear(Entity entity, LongOpenHashSet changed) {
        AABB area = entity.getBoundingBox().inflate(1);

        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(area.minX, area.minY, area.minZ), BlockPos.containing(area.maxX, area.maxY, area.maxZ))) {
            if (changed.contains(pos.asLong())) return true;
        }

        return false;
    }

    private static boolean slide(ServerLevel level, HangingEntity entity) {
        SurfaceMounted mounted = (SurfaceMounted) entity;
        Vec3 before = mounted.offgrid$getSurfaceOffset();
        Direction face = entity.getDirection();
        Direction.Axis axis = face.getAxis();
        AABB box = entity.getBoundingBox();
        Vec3 back = box.getCenter().relative(face, axis.choose(box.getXsize(), box.getYsize(), box.getZsize()) * -0.5);
        BlockPos behind = BlockPos.containing(back.relative(face, -Support.EPSILON));
        Vec3 location = Surfaces.nearestOn(level, behind, face, back, null);
        MountSpots.Hanging mount = MountSpots.hangingOffsetsFor(level, behind, face, location, homeBox(entity), entity instanceof Painting);

        List<Vec3> offsets = new ArrayList<>(mount.covered());
        offsets.addAll(mount.offsets());

        for (Vec3 offset : offsets) {
            if (Math.abs(axis.choose(offset.x, offset.y, offset.z) - axis.choose(before.x, before.y, before.z)) > Support.EPSILON) {
                continue;
            }

            mounted.offgrid$setSurfaceOffset(offset);

            if (holds(entity)) {
                send(level, entity);
                return true;
            }
        }

        mounted.offgrid$setSurfaceOffset(before);

        return false;
    }

    private static void drop(ServerLevel level, HangingEntity entity) {
        entity.discard();
        //? if >=26 {
        /*entity.dropItem(level, null);
        *///?} else {
        entity.dropItem(null);
        //?}
    }

    public static void carry(ServerLevel level, List<Occupant> carriers, Vec3 shift) {
        for (HangingEntity entity : hangingOn(level, carriers)) {
            SurfaceMounted mounted = (SurfaceMounted) entity;
            mounted.offgrid$setSurfaceOffset(mounted.offgrid$getSurfaceOffset().add(shift));
            send(level, entity);
        }
    }

    public static void push(ServerLevel level, List<BlockPos> pushed, Direction direction) {
        List<Occupant> carriers = new ArrayList<>();

        for (BlockPos pos : pushed) {
            Vec3 offset = Offsets.at(level, pos);
            carriers.add(Occupant.real(pos, OffgridLevel.of(level).getRealState(pos), offset == null ? Vec3.ZERO : offset));
        }

        for (HangingEntity entity : hangingOn(level, carriers)) {
            entity.setPos(entity.getX() + direction.getStepX(), entity.getY() + direction.getStepY(), entity.getZ() + direction.getStepZ());

            if (!hasRoom(level, entity, pushed)) {
                drop(level, entity);
            }
        }
    }

    private static Set<HangingEntity> hangingOn(ServerLevel level, List<Occupant> carriers) {
        Set<HangingEntity> hanging = new LinkedHashSet<>();

        for (Occupant carrier : carriers) {
            VoxelShape outline = carrier.outline(level);
            if (outline.isEmpty()) {
                continue;
            }

            for (HangingEntity entity : level.getEntitiesOfClass(HangingEntity.class, outline.bounds().move(carrier.pos()).inflate(0.1), SurfaceMounts::handles)) {
                if (!hanging.contains(entity) && isHeldBy(level, entity, carriers)) {
                    hanging.add(entity);
                }
            }
        }

        return hanging;
    }

    private static boolean isHeldBy(Level level, HangingEntity entity, List<Occupant> carriers) {
        List<Occupant> holders = MountSpots.holders(level, entity.getDirection(), entity.getBoundingBox());

        for (Occupant holder : holders) {
            boolean carried = false;

            for (Occupant carrier : carriers) {
                carried |= carrier.pos().equals(holder.pos());
            }

            if (!carried) return false;
        }

        return !holders.isEmpty();
    }

    private static void send(ServerLevel level, Entity entity) {
        for (ServerPlayer player : OffgridLevel.of(level).getPlayersTracking(entity.blockPosition())) {
            sendTo(player, entity);
        }
    }

    public static void sendTo(ServerPlayer player, Entity entity) {
        if (entity instanceof SurfaceMounted mounted) {
            SurfaceOffsetSync packet = new SurfaceOffsetSync(entity.getId(), mounted.offgrid$getSurfaceOffset());

            if (entity.level() instanceof ServerLevel entityLevel) {
                ImmersivePortals.sending(entityLevel, player, () -> OffgridNetwork.sendToPlayer(player, OffgridNetwork.SURFACE, packet));
            } else {
                OffgridNetwork.sendToPlayer(player, OffgridNetwork.SURFACE, packet);
            }
        }
    }
}
