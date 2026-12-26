package dev.tazer.offgrid.mixin.entity;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.tazer.offgrid.slab.MixedSlabBlock;
import dev.tazer.offgrid.slab.MixedSlabs;
import dev.tazer.offgrid.world.Cell;
import dev.tazer.offgrid.world.OffgridLevel;
import dev.tazer.offgrid.world.Overlay;
import dev.tazer.offgrid.world.OverlayContext;
import dev.tazer.offgrid.world.Overlays;
import dev.tazer.offgrid.world.SurfaceMounted;
import dev.tazer.offgrid.world.SurfaceMounts;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BiConsumer;
//? if >=26 {
/*import net.minecraft.world.entity.InsideBlockEffectApplier;
import org.spongepowered.asm.mixin.Final;
import java.util.List;
*///?}
//? if >=26.4 {
/*import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import org.spongepowered.asm.mixin.injection.ModifyArg;
*///?} else {
import net.minecraft.world.level.block.SoundType;
//?}

@Mixin(Entity.class)
public abstract class EntityMixin {

    @Shadow
    public abstract Level level();

    @Shadow
    public abstract AABB getBoundingBox();

    //? if >=26 {
    /*@Shadow
    @Final
    private InsideBlockEffectApplier.StepBasedCollector insideEffectCollector;
    *///?}

    //? if >=26.4 {
    /*@Inject(method = "applyEffectsFromBlocks(Ljava/util/List;Z)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;checkInsideBlocks(Ljava/util/List;Lnet/minecraft/world/entity/InsideBlockEffectApplier$StepBasedCollector;)V", shift = At.Shift.AFTER))
    private void offgrid$insideMoved(List<?> movements, boolean accumulate, CallbackInfo ci) {
        Level level = this.level();
        Entity self = (Entity) (Object) this;
        this.offgrid$touchMoved((host, state) -> state.entityInside(level, host, self, this.insideEffectCollector, true));
    }

    @ModifyArg(method = "applyEffectsFromBlocks(Ljava/util/List;Z)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;updateFallDistanceAndCheckFallDamage(DZLnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V"))
    private BlockState offgrid$landOnOverlay(BlockState state, @Local BlockPos pos) {
        Overlay standing = Overlays.standingOn((Entity) (Object) this, pos);
        return standing == null ? state : standing.getState();
    }
    *///?} else if >=26 {
    /*@Inject(method = "applyEffectsFromBlocks(Ljava/util/List;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;checkInsideBlocks(Ljava/util/List;Lnet/minecraft/world/entity/InsideBlockEffectApplier$StepBasedCollector;)V", shift = At.Shift.AFTER))
    private void offgrid$insideMoved(List<?> movements, CallbackInfo ci) {
        Level level = this.level();
        Entity self = (Entity) (Object) this;
        this.offgrid$touchMoved((host, state) -> state.entityInside(level, host, self, this.insideEffectCollector, true));
    }
    *///?} else {
    @Inject(method = "checkInsideBlocks()V", at = @At("TAIL"))
    private void offgrid$insideMoved(CallbackInfo ci) {
        Level level = this.level();
        Entity self = (Entity) (Object) this;
        this.offgrid$touchMoved((host, state) -> state.entityInside(level, host, self));
    }
    //?}

    @Unique
    private void offgrid$touchMoved(BiConsumer<BlockPos, BlockState> touch) {
        Level level = this.level();
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (offgrid.isEmpty()) return;
        AABB box = this.getBoundingBox().deflate(1.0E-7);
        BlockPos min = BlockPos.containing(box.minX - 1, box.minY - 1, box.minZ - 1);
        BlockPos max = BlockPos.containing(box.maxX + 1, box.maxY + 1, box.maxZ + 1);
        if (!offgrid.hasCellsIn(min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ())) return;

        for (BlockPos cursor : BlockPos.betweenClosed(min, max)) {
            Cell cell = offgrid.getCell(cursor);
            if (cell == null) {
                continue;
            }

            BlockPos host = cursor.immutable();

            if (cell.offset() != null && !box.intersects(new AABB(host)) && box.intersects(new AABB(host).move(cell.offset()))) {
                touch.accept(host, offgrid.getRealState(host));
            }

            for (Overlay overlay : cell.overlays()) {
                if (box.intersects(new AABB(host).move(overlay.getOffset()))) {
                    OverlayContext.run(level, host, overlay, () -> touch.accept(host, overlay.getState()));
                }
            }
        }
    }

    //? if >=26.4 {
    /*@WrapOperation(method = {"move", "updateFallDistanceAndCheckFallDamageForClientControlledEntity"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;", ordinal = 0))
    *///?} else if >=26 {
    /*@WrapOperation(method = {"move", "doCheckFallDamage"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;", ordinal = 0))
    *///?} else {
    @WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;", ordinal = 0))
    //?}
    private BlockState offgrid$standOnOverlay(Level level, BlockPos pos, Operation<BlockState> original) {
        BlockState state = original.call(level, pos);
        Overlay standing = Overlays.standingOn((Entity) (Object) this, pos);
        return standing == null ? state : standing.getState();
    }

    @Inject(method = "startSeenByPlayer", at = @At("TAIL"))
    private void offgrid$sendSurfaceOffset(ServerPlayer player, CallbackInfo ci) {
        if (SurfaceMounts.isMoved((Entity) (Object) this)) {
            SurfaceMounts.sendTo(player, (Entity) (Object) this);
        }
    }

    @ModifyReturnValue(method = "trackingPosition", at = @At("RETURN"))
    private Vec3 offgrid$trackHome(Vec3 original) {
        return (Object) this instanceof SurfaceMounted mounted ? original.subtract(mounted.offgrid$getSurfaceOffset()) : original;
    }

    @Inject(method = "playStepSound", at = @At("HEAD"), cancellable = true)
    private void offgrid$offgridStepSound(BlockPos pos, BlockState state, CallbackInfo ci) {
        BlockState stepped = this.offgrid$steppedState(pos, state);
        if (stepped == null) return;
        //? if >=26.4 {
        /*BlockSoundSet sounds = stepped.getSounds(this.level());
        sounds.stepSound().ifPresent(sound -> ((Entity) (Object) this).playSound(sound, sounds.volume() * 0.15f, sounds.pitch()));
        *///?} else {
        SoundType sound = stepped.getSoundType();
        ((Entity) (Object) this).playSound(sound.getStepSound(), sound.getVolume() * 0.15f, sound.getPitch());
        //?}
        ci.cancel();
    }

    @Unique
    @Nullable
    private BlockState offgrid$steppedState(BlockPos pos, BlockState state) {
        Overlay standing = Overlays.standingOn((Entity) (Object) this, pos);
        if (standing != null) return standing.getState();
        if (!(state.getBlock() instanceof MixedSlabBlock)) return null;
        return MixedSlabs.half(this.level(), pos, MixedSlabs.containsSecond(((Entity) (Object) this).position(), pos, state.getValue(MixedSlabBlock.AXIS)));
    }
}
