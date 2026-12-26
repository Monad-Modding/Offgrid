//? if <26 {
package dev.tazer.offgrid.mixin.compat.flywheel;

import dev.engine_room.flywheel.impl.visualization.storage.BlockEntityStorage;
import dev.tazer.offgrid.client.OverlayBlockEntities;
import dev.tazer.offgrid.platform.condition.IfModPresent;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@IfModPresent("flywheel")
@Mixin(value = BlockEntityStorage.class, remap = false)
public abstract class BlockEntityStorageMixin {

    @Inject(method = "willAccept", at = @At("HEAD"), cancellable = true)
    private void offgrid$refuseMoved(BlockEntity blockEntity, CallbackInfoReturnable<Boolean> cir) {
        if (OverlayBlockEntities.isMoved(blockEntity)) {
            cir.setReturnValue(false);
        }
    }
}
//?}
