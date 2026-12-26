package dev.tazer.offgrid.mixin.block;

import com.llamalad7.mixinextras.sugar.Local;
import dev.tazer.offgrid.world.Offsets;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(BasePressurePlateBlock.class)
public abstract class BasePressurePlateBlockMixin {

    @ModifyVariable(method = "getEntityCount", at = @At("HEAD"), argsOnly = true)
    private static AABB offgrid$searchOnPlate(AABB box, @Local(argsOnly = true) Level level) {
        return box.move(Offsets.current(level, BlockPos.containing(box.getCenter())));
    }
}
