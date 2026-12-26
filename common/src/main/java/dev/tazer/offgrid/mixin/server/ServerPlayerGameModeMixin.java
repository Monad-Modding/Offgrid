package dev.tazer.offgrid.mixin.server;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.tazer.offgrid.slab.MixedSlabBlock;
import dev.tazer.offgrid.slab.MixedSlabs;
import dev.tazer.offgrid.world.Scope;
import dev.tazer.offgrid.world.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {

    @Shadow
    protected ServerLevel level;

    @Shadow
    @Final
    protected ServerPlayer player;

    @Shadow
    private boolean hasDelayedDestroy;

    @Shadow
    private BlockPos delayedDestroyPos;

    @Unique
    @Nullable
    private MixedSlabs.MinedHalf offgrid$minedHalf;

    @Inject(method = "handleBlockBreakAction", at = @At("RETURN"))
    private void offgrid$rememberHalf(CallbackInfo ci) {
        if (!this.hasDelayedDestroy || this.offgrid$minedHalf != null) return;
        BlockState state = this.level.getBlockState(this.delayedDestroyPos);
        if (state.getBlock() instanceof MixedSlabBlock) {
            this.offgrid$minedHalf = new MixedSlabs.MinedHalf(this.delayedDestroyPos, MixedSlabs.targetsSecond(this.player, this.delayedDestroyPos, state.getValue(MixedSlabBlock.AXIS)));
        }
    }

    @WrapMethod(method = "tick")
    private void offgrid$breakMinedHalf(Operation<Void> original) {
        if (this.offgrid$minedHalf != null && !(this.level.getBlockState(this.offgrid$minedHalf.pos()).getBlock() instanceof MixedSlabBlock)) {
            this.hasDelayedDestroy = false;
        }

        if (this.offgrid$minedHalf == null) {
            original.call();
        } else {
            Scope.run(Scope.MINED_HALF, this.offgrid$minedHalf, original::call);
        }

        if (!this.hasDelayedDestroy) {
            this.offgrid$minedHalf = null;
        }
    }

    @WrapMethod(method = "useItemOn")
    private InteractionResult offgrid$transactUse(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
        return Transaction.run(player, level, hit.getBlockPos(), () -> original.call(player, level, stack, hand, hit));
    }
}
