package dev.tazer.offgrid.mixin.placement;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.tazer.offgrid.world.Layers;
import dev.tazer.offgrid.world.Placement;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockItem.class)
public abstract class BlockItemMixin {

    @WrapMethod(method = "place")
    private InteractionResult offgrid$placeOffgrid(BlockPlaceContext context, Operation<InteractionResult> original) {
        BlockItem item = (BlockItem) (Object) this;
        return Layers.preserving(item, context, () -> Placement.place(item, context, original::call));
    }

    @Nullable
    @WrapOperation(method = "place", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/BlockItem;getPlacementState(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState offgrid$placePlanned(BlockItem item, BlockPlaceContext context, Operation<BlockState> original) {
        BlockState planned = Placement.planned(context);
        return planned == null ? original.call(item, context) : planned;
    }
}
