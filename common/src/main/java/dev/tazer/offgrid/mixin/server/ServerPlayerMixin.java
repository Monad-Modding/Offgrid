package dev.tazer.offgrid.mixin.server;

import dev.tazer.offgrid.world.Interactions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=26.3 {
/*import net.minecraft.world.level.block.entity.SignTextSlot;
*///?}
//? if <26 {
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.tazer.offgrid.world.Overlay;
import dev.tazer.offgrid.world.Overlays;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
//?}

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {

    @Inject(method = "openTextEdit", at = @At("HEAD"), cancellable = true)
    //? if >=26.3 {
    /*private void offgrid$openOverlaySign(SignBlockEntity sign, SignTextSlot slot, CallbackInfo ci) {
        boolean front = slot == SignTextSlot.FRONT;
    *///?} else {
    private void offgrid$openOverlaySign(SignBlockEntity sign, boolean front, CallbackInfo ci) {
    //?}
        if (Interactions.openSign((ServerPlayer) (Object) this, sign, front)) {
            ci.cancel();
        }
    }

    //? if <26 {
    @WrapOperation(method = "doCheckFallDamage", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState offgrid$landOnOverlay(Level level, BlockPos pos, Operation<BlockState> original) {
        Overlay standing = Overlays.standingOn((ServerPlayer) (Object) this, pos);
        return standing == null ? original.call(level, pos) : standing.getState();
    }
    //?}
}
