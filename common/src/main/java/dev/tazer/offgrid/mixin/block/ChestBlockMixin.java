package dev.tazer.offgrid.mixin.block;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.tazer.offgrid.world.Offsets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
//? if <26 {
import net.minecraft.world.item.context.BlockPlaceContext;
//?}
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChestBlock.class)
public abstract class ChestBlockMixin {

    //? if >=26 {
    /*@ModifyReturnValue(method = "candidatePartnerFacing", at = @At("RETURN"))
    private @Nullable Direction offgrid$joinLevel(@Nullable Direction facing, Level level, BlockPos pos, Direction side) {
        return facing == null || Offsets.areLevel(level, pos, pos.relative(side)) ? facing : null;
    }
    *///?} else {
    @ModifyReturnValue(method = "candidatePartnerFacing", at = @At("RETURN"))
    private @Nullable Direction offgrid$joinLevel(@Nullable Direction facing, BlockPlaceContext context, Direction side) {
        BlockPos pos = context.getClickedPos();
        return facing == null || Offsets.areLevel(context.getLevel(), pos, pos.relative(side)) ? facing : null;
    }
    //?}
}
