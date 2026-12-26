//? if <26 {
package dev.tazer.offgrid.mixin.compat.flywheel;

import dev.engine_room.flywheel.impl.visualization.VisualizationManagerImpl;
import dev.tazer.offgrid.platform.condition.IfModPresent;
import dev.tazer.offgrid.world.Offsets;
import dev.tazer.offgrid.world.OverlayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@IfModPresent("flywheel")
@Mixin(value = VisualizationManagerImpl.class, remap = false)
public abstract class VisualizationManagerImplMixin {

    @Inject(method = "supportsVisualization", at = @At("HEAD"), cancellable = true)
    private static void offgrid$renderMovedNormally(CallbackInfoReturnable<Boolean> cir) {
        if (OverlayContext.current() != null || Offsets.isSuppressed()) {
            cir.setReturnValue(false);
        }
    }
}
//?}
