package dev.tazer.offgrid.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.tazer.offgrid.slab.MixedSlabBlock;
import dev.tazer.offgrid.slab.MixedSlabs;
import dev.tazer.offgrid.world.MovingBlockData;
import dev.tazer.offgrid.world.SlabMergeHolder;
import dev.tazer.offgrid.world.SurfaceMounts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PistonBaseBlock.class)
public abstract class PistonBaseBlockMixin {

    @WrapOperation(method = "isPushable", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getPistonPushReaction()Lnet/minecraft/world/level/material/PushReaction;"))
    private static PushReaction offgrid$mixedSlabReaction(BlockState state, Operation<PushReaction> original, @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos) {
        PushReaction reaction = original.call(state);
        return state.getBlock() instanceof MixedSlabBlock ? MixedSlabs.pushReaction(level, pos, reaction) : reaction;
    }

    @WrapOperation(method = "isPushable", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;hasBlockEntity()Z"))
    private static boolean offgrid$mixedSlabsMove(BlockState state, Operation<Boolean> original) {
        return original.call(state) && !(state.getBlock() instanceof MixedSlabBlock);
    }

    @WrapOperation(method = "moveBlocks", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;resolve()Z"))
    private boolean offgrid$loadStanding(PistonStructureResolver resolver, Operation<Boolean> original, @Local(argsOnly = true) Level level) {
        if (!original.call(resolver)) return false;

        if (level instanceof ServerLevel serverLevel) {
            SurfaceMounts.push(serverLevel, resolver.getToPush(), resolver.getPushDirection());
        }

        MovingBlockData.loadStanding(level, resolver.getToPush());

        return true;
    }

    @WrapOperation(method = "moveBlocks", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/piston/MovingPistonBlock;newMovingBlockEntity(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;ZZ)Lnet/minecraft/world/level/block/entity/BlockEntity;", ordinal = 0))
    private BlockEntity offgrid$captureMovingBlock(BlockPos pos, BlockState movingState, BlockState movedState, Direction facing, boolean extending, boolean sourcePiston, Operation<BlockEntity> original, @Local(argsOnly = true) Level level, @Local PistonStructureResolver resolver) {
        BlockState fixed = ((SlabMergeHolder) resolver).offgrid$getSlabMerges().get(pos);
        MixedSlabs.Merge merge = fixed == null ? null : MixedSlabs.merge(movedState, fixed, extending ? facing : facing.getOpposite());
        BlockEntity moving = original.call(pos, movingState, merge == null ? movedState : merge.state(), facing, extending, sourcePiston);
        MovingBlockData.capture(level, pos.relative(extending ? facing.getOpposite() : facing), moving, merge);
        return moving;
    }
}
