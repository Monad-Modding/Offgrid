package dev.tazer.offgrid.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.tazer.offgrid.world.SurfaceMounts;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
//? if <1.21 {
/*import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
*///?}

@Mixin(ItemFrame.class)
public abstract class ItemFrameMixin {

    @Shadow
    private boolean fixed;

    @WrapMethod(method = "survives")
    private boolean offgrid$surviveOnSurface(Operation<Boolean> original) {
        return this.fixed ? original.call() : SurfaceMounts.survives((ItemFrame) (Object) this, original::call);
    }
    //? if <1.21 {

    /*@Inject(method = "recalculateBoundingBox", at = @At("TAIL"))
    private void offgrid$mountOnSurface(CallbackInfo ci) {
        SurfaceMounts.shift((ItemFrame) (Object) this);
    }
    *///?}
}
