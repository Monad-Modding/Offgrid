package dev.tazer.offgrid.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.tazer.offgrid.world.Overlays;
import dev.tazer.offgrid.world.Replacement;
import net.minecraft.commands.arguments.blocks.BlockInput;
import net.minecraft.core.BlockPos;
import net.minecraft.server.commands.SetBlockCommand;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SetBlockCommand.class)
public abstract class SetBlockCommandMixin {

    @WrapOperation(method = "setBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;destroyBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
    private static boolean offgrid$destroyOverlays(ServerLevel level, BlockPos pos, boolean drop, Operation<Boolean> original) {
        Overlays.destroyAll(level, pos);
        return original.call(level, pos, drop);
    }

    @WrapOperation(method = "setBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/commands/arguments/blocks/BlockInput;place(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;I)Z"))
    private static boolean offgrid$replaceOverlays(BlockInput block, ServerLevel level, BlockPos pos, int flags, Operation<Boolean> original) {
        return Replacement.all(level, pos).place(level, pos, block.getState(), () -> original.call(block, level, pos, flags));
    }
}
