package dev.tazer.offgrid.mixin.block;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.tazer.offgrid.world.Swing;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(DoorBlock.class)
public abstract class DoorBlockMixin {

    @WrapMethod(method = "setOpen")
    private void offgrid$quietWhenStuck(@Nullable Entity entity, Level level, BlockState state, BlockPos pos, boolean open, Operation<Void> original) {
        Swing.run(level, pos, state, () -> original.call(entity, level, state, pos, open));
    }
}
