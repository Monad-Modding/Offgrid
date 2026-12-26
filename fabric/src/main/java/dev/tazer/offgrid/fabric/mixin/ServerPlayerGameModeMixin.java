package dev.tazer.offgrid.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.tazer.offgrid.slab.MixedSlabBlock;
import dev.tazer.offgrid.slab.MixedSlabs;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {

    @Shadow
    @Final
    protected ServerPlayer player;

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
    private boolean offgrid$breakOneHalf(ServerLevel level, BlockPos pos, boolean moving, Operation<Boolean> original, @Share("half") LocalRef<BlockState> half) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof MixedSlabBlock) {
            half.set(MixedSlabs.half(level, pos, MixedSlabs.targetsSecond(this.player, pos, state.getValue(MixedSlabBlock.AXIS))));
        }

        if (state.getBlock() instanceof MixedSlabBlock && MixedSlabBlock.breakHalf(level, pos, state, this.player)) return true;
        return original.call(level, pos, moving);
    }

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;hasCorrectToolForDrops(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean offgrid$harvestHalf(ServerPlayer player, BlockState state, Operation<Boolean> original, @Share("half") LocalRef<BlockState> half) {
        return original.call(player, half.get() == null ? state : half.get());
    }
}
