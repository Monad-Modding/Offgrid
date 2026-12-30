package dev.tazer.offgrid.mixin.block;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.tazer.offgrid.slab.MixedSlabs;
import dev.tazer.offgrid.world.Cell;
import dev.tazer.offgrid.world.OffgridLevel;
import dev.tazer.offgrid.world.Connections;
import dev.tazer.offgrid.world.Layers;
import dev.tazer.offgrid.world.Offsets;
import dev.tazer.offgrid.world.Overlay;
import dev.tazer.offgrid.world.OverlayContext;
import dev.tazer.offgrid.world.OverlayShapes;
import dev.tazer.offgrid.world.Overlays;
import dev.tazer.offgrid.world.Placement;
import dev.tazer.offgrid.world.Scope;
import dev.tazer.offgrid.world.Signals;
import dev.tazer.offgrid.world.Swing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=1.21.2 {
/*import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
*///?}
//? if >=1.21 {
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;

import java.util.function.BiConsumer;
//?}

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {

    @Shadow
    protected abstract BlockState asState();

    @Shadow
    public abstract boolean hasOffsetFunction();

    @ModifyReturnValue(method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;", at = @At("RETURN"))
    private VoxelShape offgrid$offsetShape(VoxelShape original, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (original.isEmpty() || level == EmptyBlockGetter.INSTANCE) return original;
        Vec3 offset = this.hasOffsetFunction() ? Offsets.shapeShift(level, pos, this.asState(), original) : Offsets.of(level, pos, this.asState());
        return offset == null ? original : original.move(offset.x, offset.y, offset.z);
    }

    @ModifyReturnValue(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;", at = @At("RETURN"))
    private VoxelShape offgrid$offgridCollision(VoxelShape original, BlockGetter level, BlockPos pos, CollisionContext context) {
        OffgridLevel offgrid = OffgridLevel.find(level);
        if (offgrid == null) return original;
        Cell cell = offgrid.getCell(pos.getX(), pos.getY(), pos.getZ());
        if (cell == null || OverlayContext.isActiveAt(level, pos) || Offsets.isOffThread(level)) return original;
        VoxelShape result = original;
        if (cell.offset() != null && !result.isEmpty() && level.getBlockState(pos).is(this.asState().getBlock())) {
            result = result.move(cell.offset().x, cell.offset().y, cell.offset().z);
        }

        for (Overlay overlay : cell.overlays()) {
            VoxelShape collision = OverlayShapes.collision(level, pos, overlay, context);
            if (!collision.isEmpty()) {
                result = Shapes.joinUnoptimized(result, collision, BooleanOp.OR);
            }
        }

        return result;
    }

    //? if >=1.21.2 {
    /*@ModifyReturnValue(method = "getOffset", at = @At("RETURN"))
    private Vec3 offgrid$stayStill(Vec3 original) {
        return Scope.get(Scope.STILL_SHAPE) ? Vec3.ZERO : original;
    }
    *///?} else {
    @ModifyReturnValue(method = "getOffset", at = @At("RETURN"))
    private Vec3 offgrid$renderOffset(Vec3 original, BlockGetter level, BlockPos pos) {
        if (Scope.get(Scope.STILL_SHAPE)) return Vec3.ZERO;
        if (Offsets.isSuppressed()) return original;
        Vec3 offset = Offsets.shift(level, pos, this.asState());
        return offset == null ? original : original.add(offset);
    }
    //?}

    //? if >=1.21.2 {
    /*@WrapMethod(method = "updateShape")
    private BlockState offgrid$seeInside(LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighbourPos, BlockState neighbour, RandomSource random, Operation<BlockState> original) {
        BlockState seen = Layers.forShape(this.asState(), level, pos, neighbourPos, Connections.forShape(this.asState(), level, pos, neighbourPos, neighbour));
        return Connections.look(this.asState(), level, pos, () -> original.call(level, ticks, pos, direction, neighbourPos, seen, random));
    }
    *///?} else {
    @WrapMethod(method = "updateShape")
    private BlockState offgrid$seeInside(Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos, Operation<BlockState> original) {
        BlockState seen = Layers.forShape(this.asState(), level, pos, neighbourPos, Connections.forShape(this.asState(), level, pos, neighbourPos, neighbour));
        return Connections.look(this.asState(), level, pos, () -> original.call(direction, seen, level, pos, neighbourPos));
    }
    //?}

    //? if >=1.21.2 {
    /*@ModifyReturnValue(method = "updateShape", at = @At("RETURN"))
    private BlockState offgrid$staysPut(BlockState updated, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction) {
        return updated.isAir() && !this.asState().isAir() && Placement.staysPut(this.asState(), level, pos, pos.relative(direction)) ? this.asState() : updated;
    }
    *///?} else {
    @ModifyReturnValue(method = "updateShape", at = @At("RETURN"))
    private BlockState offgrid$staysPut(BlockState updated, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos) {
        return updated.isAir() && !this.asState().isAir() && Placement.staysPut(this.asState(), level, pos, pos.relative(direction)) ? this.asState() : updated;
    }
    //?}

    @ModifyReturnValue(method = "canBeReplaced(Lnet/minecraft/world/item/context/BlockPlaceContext;)Z", at = @At("RETURN"))
    private boolean offgrid$cutThroughLayer(boolean original, BlockPlaceContext context) {
        if (original || context instanceof DirectionalPlaceContext) return original;
        return Layers.yields(this.asState(), context) || MixedSlabs.canMergeInto(this.asState(), context);
    }

    @ModifyReturnValue(method = "canSurvive", at = @At("RETURN"))
    private boolean offgrid$offgridSurvival(boolean original, LevelReader level, BlockPos pos) {
        return original || Placement.assistSurvival(this.asState(), level, pos);
    }

    @ModifyReturnValue(method = "isFaceSturdy(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/block/SupportType;)Z", at = @At("RETURN"))
    private boolean offgrid$sturdyWherePlaced(boolean original, BlockGetter level, BlockPos pos, Direction face, SupportType type) {
        return original || Placement.holdsPlaced(level, pos, face);
    }

    //? if >=1.21.2 {
    /*@WrapMethod(method = "handleNeighborChanged")
    private void offgrid$quietWhenStuck(Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean moving, Operation<Void> original) {
        Swing.run(level, pos, this.asState(), () -> original.call(level, pos, block, orientation, moving));
    }

    @WrapMethod(method = "onExplosionHit")
    private void offgrid$quietWhenBlasted(ServerLevel level, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> drops, Operation<Void> original) {
        Swing.run(level, pos, this.asState(), () -> original.call(level, pos, explosion, drops));
    }

    @Inject(method = "onExplosionHit", at = @At("HEAD"))
    private void offgrid$blastOverlays(ServerLevel level, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> drops, CallbackInfo ci) {
        Cell cell = Overlays.notifiedCell(level, pos);
        if (cell == null) return;

        for (Overlay overlay : cell.overlays()) {
            if (OffgridLevel.of(level).contains(pos, overlay)) {
                OverlayContext.run(level, pos, overlay, () -> overlay.getState().onExplosionHit(level, pos, explosion, drops));
            }
        }
    }

    @Inject(method = "handleNeighborChanged", at = @At("TAIL"))
    private void offgrid$notifyOverlays(Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean moving, CallbackInfo ci) {
        Cell cell = Overlays.notifiedCell(level, pos);
        if (cell == null) return;

        for (Overlay overlay : cell.overlays()) {
            if (OffgridLevel.of(level).contains(pos, overlay)) {
                OverlayContext.run(level, pos, overlay, () -> overlay.getState().handleNeighborChanged(level, pos, block, orientation, moving));
            }
        }
    }
    *///?} else if >=1.21 {
    @WrapMethod(method = "handleNeighborChanged")
    private void offgrid$quietWhenStuck(Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving, Operation<Void> original) {
        Swing.run(level, pos, this.asState(), () -> original.call(level, pos, block, fromPos, moving));
    }

    @WrapMethod(method = "onExplosionHit")
    private void offgrid$quietWhenBlasted(Level level, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> drops, Operation<Void> original) {
        Swing.run(level, pos, this.asState(), () -> original.call(level, pos, explosion, drops));
    }

    @Inject(method = "onExplosionHit", at = @At("HEAD"))
    private void offgrid$blastOverlays(Level level, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> drops, CallbackInfo ci) {
        Cell cell = Overlays.notifiedCell(level, pos);
        if (cell == null) return;

        for (Overlay overlay : cell.overlays()) {
            if (OffgridLevel.of(level).contains(pos, overlay)) {
                OverlayContext.run(level, pos, overlay, () -> overlay.getState().onExplosionHit(level, pos, explosion, drops));
            }
        }
    }

    @Inject(method = "handleNeighborChanged", at = @At("TAIL"))
    private void offgrid$notifyOverlays(Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving, CallbackInfo ci) {
        Cell cell = Overlays.notifiedCell(level, pos);
        if (cell == null) return;

        for (Overlay overlay : cell.overlays()) {
            if (OffgridLevel.of(level).contains(pos, overlay)) {
                OverlayContext.run(level, pos, overlay, () -> overlay.getState().handleNeighborChanged(level, pos, block, fromPos, moving));
            }
        }
    }
    //?} else {
    /*@WrapMethod(method = "neighborChanged")
    private void offgrid$quietWhenStuck(Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving, Operation<Void> original) {
        Swing.run(level, pos, this.asState(), () -> original.call(level, pos, block, fromPos, moving));
    }

    @Inject(method = "neighborChanged", at = @At("TAIL"))
    private void offgrid$notifyOverlays(Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving, CallbackInfo ci) {
        Cell cell = Overlays.notifiedCell(level, pos);
        if (cell == null) return;

        for (Overlay overlay : cell.overlays()) {
            if (OffgridLevel.of(level).contains(pos, overlay)) {
                OverlayContext.run(level, pos, overlay, () -> overlay.getState().neighborChanged(level, pos, block, fromPos, moving));
            }
        }
    }
    *///?}

    //? if >=1.21.2 {
    /*@Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void offgrid$touchWhereItIs(Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean precise, CallbackInfo ci) {
    *///?} else {
    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void offgrid$touchWhereItIs(Level level, BlockPos pos, Entity entity, CallbackInfo ci) {
    //?}
        Vec3 offset = Offsets.of(level, pos, this.asState());
        if (offset != null && !new AABB(pos).move(offset).intersects(entity.getBoundingBox())) {
            ci.cancel();
        }
    }

    @ModifyReturnValue(method = "getSignal", at = @At("RETURN"))
    private int offgrid$overlaySignal(int original, BlockGetter level, BlockPos pos, Direction direction) {
        return Signals.adjust(this.asState(), level, pos, direction, false, original);
    }

    @ModifyReturnValue(method = "getDirectSignal", at = @At("RETURN"))
    private int offgrid$overlayDirectSignal(int original, BlockGetter level, BlockPos pos, Direction direction) {
        return Signals.adjust(this.asState(), level, pos, direction, true, original);
    }

    @ModifyReturnValue(method = "isRedstoneConductor", at = @At("RETURN"))
    private boolean offgrid$conductRelocated(boolean original, BlockGetter level, BlockPos pos) {
        if (original || !(level instanceof Level real)) return original;
        return !OffgridLevel.of(real).isEmpty() && Offsets.hostsRelocatedSource(real, pos);
    }
}
