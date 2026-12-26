package dev.tazer.offgrid.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
//? if >=26 {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
*///?}
import dev.tazer.offgrid.world.OverlayFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(FlowingFluid.class)
public abstract class FlowingFluidMixin {

    //? if >=26 {
    /*@ModifyReturnValue(method = "canHoldFluid", at = @At("RETURN"))
    private static boolean offgrid$holdPastMoved(boolean original, BlockGetter level, BlockPos pos, BlockState state) {
        return original || OverlayFluids.flowsPast(level, pos);
    }

    @ModifyExpressionValue(method = "canMaybePassThrough", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FlowingFluid;canHoldAnyFluid(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean offgrid$flowPastMoved(boolean original, @Local(argsOnly = true) BlockGetter level, @Local(argsOnly = true, ordinal = 1) BlockPos pos) {
        return original || OverlayFluids.flowsPast(level, pos);
    }
    *///?} else {
    @ModifyReturnValue(method = "canHoldFluid", at = @At("RETURN"))
    private boolean offgrid$holdPastMoved(boolean original, BlockGetter level, BlockPos pos, BlockState state) {
        return original || OverlayFluids.flowsPast(level, pos);
    }
    //?}

    @ModifyVariable(method = "spreadTo", at = @At("HEAD"), argsOnly = true)
    private BlockState offgrid$spreadPastMoved(BlockState state, LevelAccessor level, BlockPos pos) {
        return OverlayFluids.flowsPast(level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }
}
