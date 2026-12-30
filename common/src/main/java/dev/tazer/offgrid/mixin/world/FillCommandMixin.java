package dev.tazer.offgrid.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.tazer.offgrid.world.Replacement;
import net.minecraft.commands.arguments.blocks.BlockInput;
import net.minecraft.core.BlockPos;
import net.minecraft.server.commands.FillCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Predicate;

//? if <1.21.5 {
import net.minecraft.server.commands.SetBlockCommand;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
//?}

@Mixin(FillCommand.class)
public abstract class FillCommandMixin {

    @Unique
    private static Replacement offgrid$replaced(LocalRef<Replacement> matched, ServerLevel level, BlockPos pos) {
        return matched.get() == null ? Replacement.all(level, pos) : matched.get();
    }

    @WrapOperation(method = "fillBlocks", at = @At(value = "INVOKE", target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z"))
    private static boolean offgrid$matchOverlays(Predicate<BlockInWorld> filter, Object block, Operation<Boolean> original, @Share("matched") LocalRef<Replacement> matched) {
        BlockInWorld place = (BlockInWorld) block;
        Replacement found = Replacement.matching((ServerLevel) place.getLevel(), place.getPos(), filter, original.call(filter, block));
        matched.set(found);

        return found.host() || !found.overlays().isEmpty();
    }

    //? if >=1.21.5 {
    /*@WrapOperation(method = "fillBlocks", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/commands/FillCommand$Affector;affect(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)Z"))
    private static boolean offgrid$destroyOverlays(FillCommand.Affector affector, ServerLevel level, BlockPos pos, Operation<Boolean> original, @Share("matched") LocalRef<Replacement> matched) {
        Replacement replaced = offgrid$replaced(matched, level, pos);
        boolean destroyed = replaced.onOverlays(level, pos, () -> original.call(affector, level, pos));

        return replaced.host() && original.call(affector, level, pos) || destroyed;
    }
    *///?} else {
    @WrapOperation(method = "fillBlocks", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/commands/SetBlockCommand$Filter;filter(Lnet/minecraft/world/level/levelgen/structure/BoundingBox;Lnet/minecraft/core/BlockPos;Lnet/minecraft/commands/arguments/blocks/BlockInput;Lnet/minecraft/server/level/ServerLevel;)Lnet/minecraft/commands/arguments/blocks/BlockInput;"))
    private static BlockInput offgrid$destroyOverlays(SetBlockCommand.Filter mode, BoundingBox area, BlockPos pos, BlockInput block, ServerLevel level, Operation<BlockInput> original, @Share("matched") LocalRef<Replacement> matched) {
        offgrid$replaced(matched, level, pos).onOverlays(level, pos, () -> original.call(mode, area, pos, block, level) != null);
        return original.call(mode, area, pos, block, level);
    }

    @WrapOperation(method = "fillBlocks", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/Clearable;tryClear(Ljava/lang/Object;)V"))
    private static void offgrid$keepUnmatched(Object blockEntity, Operation<Void> original, @Share("matched") LocalRef<Replacement> matched) {
        if (matched.get() == null || matched.get().host()) {
            original.call(blockEntity);
        }
    }
    //?}

    @WrapOperation(method = "fillBlocks", at = @At(value = "INVOKE", target = "Lnet/minecraft/commands/arguments/blocks/BlockInput;place(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;I)Z"))
    private static boolean offgrid$replaceOverlays(BlockInput block, ServerLevel level, BlockPos pos, int flags, Operation<Boolean> original, @Share("matched") LocalRef<Replacement> matched) {
        return offgrid$replaced(matched, level, pos).place(level, pos, block.getState(), () -> original.call(block, level, pos, flags));
    }
}
