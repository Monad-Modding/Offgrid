package dev.tazer.offgrid.mixin.compat.fastitemframes;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.tazer.offgrid.compat.fastitemframes.FrameBlocks;
import dev.tazer.offgrid.platform.condition.IfModPresent;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
//? if >=26 {
/*import fuzs.fastitemframes.common.handler.ItemFrameHandler;
*///?} else {
import fuzs.fastitemframes.handler.ItemFrameHandler;
//?}

@Pseudo
@IfModPresent("fastitemframes")
@Mixin(value = ItemFrameHandler.class, remap = false)
public abstract class ItemFrameHandlerMixin {

    @ModifyExpressionValue(method = "onEntityLoad", at = @At(value = "NEW", target = "(ILjava/lang/Runnable;)Lnet/minecraft/server/TickTask;", remap = true))
    private static TickTask offgrid$keepOffset(TickTask original, @Local(argsOnly = true) Entity entity, @Local(argsOnly = true) ServerLevel level) {
        return new TickTask(original.getTick(), () -> FrameBlocks.convert(level, (ItemFrame) entity, original));
    }
}
