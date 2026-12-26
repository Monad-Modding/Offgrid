package dev.tazer.offgrid.mixin.world;

import dev.tazer.offgrid.slab.MixedSlabs;
import dev.tazer.offgrid.world.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class LevelMixin implements OffgridLevelHolder {

    @Unique
    private final OffgridLevel offgrid$offgridLevel = new OffgridLevel((Level) (Object) this);

    @Override
    public OffgridLevel offgrid$getOffgridLevel() {
        return this.offgrid$offgridLevel;
    }

    @Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
    private void offgrid$overlayState(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        OverlayContext.Frame frame = OverlayContext.at((Level) (Object) this, pos);
        if (frame != null && frame.getOverlay() != null) {
            cir.setReturnValue(frame.getOverlay().getState());
            return;
        }

        BlockState half = MixedSlabs.viewedHalf(pos);
        BlockState viewed = half == null ? Connections.viewedAt((Level) (Object) this, pos) : half;
        if (viewed != null) {
            cir.setReturnValue(viewed);
        }
    }

    @Inject(method = "getFluidState", at = @At("HEAD"), cancellable = true)
    private void offgrid$overlayFluid(BlockPos pos, CallbackInfoReturnable<FluidState> cir) {
        OverlayContext.Frame frame = OverlayContext.at((Level) (Object) this, pos);
        if (frame != null && frame.getOverlay() != null) {
            cir.setReturnValue(frame.getOverlay().getState().getFluidState());
        }
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"), cancellable = true)
    private void offgrid$overlaySetBlock(BlockPos pos, BlockState state, int flags, int recursionLeft, CallbackInfoReturnable<Boolean> cir) {
        Level level = (Level) (Object) this;
        OverlayContext.Frame frame = OverlayContext.at(level, pos);
        if (frame != null && frame.getOverlay() != null) {
            cir.setReturnValue(Overlays.applyState(level, frame.getHost(), frame.getOverlay(), state, flags));
            return;
        }

        if (Overlays.refusesChange(level, pos, state)) {
            cir.setReturnValue(false);
            return;
        }

        BlockState allowed = Overlays.swing(level, pos, state);
        if (allowed != state) {
            cir.setReturnValue(level.setBlock(pos, allowed, flags, recursionLeft));
        }
    }

    @Inject(method = "getBlockEntity", at = @At("HEAD"), cancellable = true)
    private void offgrid$overlayBlockEntity(BlockPos pos, CallbackInfoReturnable<BlockEntity> cir) {
        Level level = (Level) (Object) this;
        OverlayContext.Frame frame = OverlayContext.at(level, pos);
        if (frame != null && frame.getOverlay() != null) {
            cir.setReturnValue(frame.getOverlay().materialize(level, frame.getHost()));
            return;
        }

        BlockEntity viewed = BlockEntities.viewedAt(pos);
        if (viewed != null) {
            cir.setReturnValue(viewed);
        }
    }

    @Inject(method = "getBlockEntity", at = @At("RETURN"), cancellable = true)
    private void offgrid$focusedOverlayBlockEntity(BlockPos pos, CallbackInfoReturnable<BlockEntity> cir) {
        if (cir.getReturnValue() != null) return;
        BlockEntity focused = OverlayFocus.blockEntityAt((Level) (Object) this, pos);
        if (focused != null) {
            cir.setReturnValue(focused);
        }
    }

    @Inject(method = "removeBlockEntity", at = @At("HEAD"), cancellable = true)
    private void offgrid$keepHostBlockEntity(BlockPos pos, CallbackInfo ci) {
        if (OverlayContext.isActiveAt((Level) (Object) this, pos)) {
            ci.cancel();
        }
    }
}
