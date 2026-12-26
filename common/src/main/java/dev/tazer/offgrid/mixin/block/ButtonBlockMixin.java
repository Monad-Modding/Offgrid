package dev.tazer.offgrid.mixin.block;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.tazer.offgrid.world.OverlayContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ButtonBlock.class)
public abstract class ButtonBlockMixin {

    @ModifyExpressionValue(method = "checkPressed", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape offgrid$searchOnButton(VoxelShape shape, @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos) {
        OverlayContext.Frame frame = OverlayContext.at(level, pos);
        if (frame == null || frame.getOverlay() == null) return shape;
        Vec3 offset = frame.getOverlay().getOffset();
        return shape.move(offset.x, offset.y, offset.z);
    }
}
