//? if >=26.4 {
/*package dev.tazer.offgrid.fabric.mixin.compat.indigo;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.tazer.offgrid.platform.condition.IfModPresent;
import dev.tazer.offgrid.world.Offsets;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.TerrainAltModelBlockRendererImpl;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@IfModPresent("fabric-renderer-indigo")
@Mixin(TerrainAltModelBlockRendererImpl.class)
public abstract class TerrainAltModelBlockRendererImplMixin {

    @Unique
    @Nullable
    private Vec3 offgrid$offset;

    @Inject(method = "tesselateBlock", at = @At("HEAD"))
    private void offgrid$findOffset(CallbackInfo ci, @Local(argsOnly = true) BlockAndTintGetter level, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) BlockState state) {
        this.offgrid$offset = Offsets.isSuppressed() ? null : Offsets.shift(level, pos, state);
    }

    @ModifyReturnValue(method = "transform", at = @At("RETURN"))
    private boolean offgrid$offsetQuad(boolean drawn, @Local(argsOnly = true) MutableQuadView quad) {
        if (drawn && this.offgrid$offset != null) {
            quad.translate((float) this.offgrid$offset.x, (float) this.offgrid$offset.y, (float) this.offgrid$offset.z);
        }

        return drawn;
    }
}
*///?}
