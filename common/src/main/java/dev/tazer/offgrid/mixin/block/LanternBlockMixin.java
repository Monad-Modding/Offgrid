package dev.tazer.offgrid.mixin.block;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.tazer.offgrid.world.Placement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LanternBlock.class, priority = 900)
public abstract class LanternBlockMixin {

    @ModifyReturnValue(method = "canSurvive", at = @At("RETURN"))
    private boolean offgrid$staysUp(boolean original, BlockState state, LevelReader level, BlockPos pos) {
        return original || Placement.assistSurvival(state, level, pos);
    }
}
