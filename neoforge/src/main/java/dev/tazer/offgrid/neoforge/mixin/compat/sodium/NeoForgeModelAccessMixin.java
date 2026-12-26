//? if <26 {
package dev.tazer.offgrid.neoforge.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.tazer.offgrid.client.ConnectionView;
import dev.tazer.offgrid.platform.condition.IfModPresent;
import net.caffeinemc.mods.sodium.neoforge.model.NeoForgeModelAccess;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@IfModPresent("sodium")
@Mixin(value = NeoForgeModelAccess.class, remap = false)
public abstract class NeoForgeModelAccessMixin {

    @WrapOperation(method = "getModelData", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/model/BakedModel;getModelData(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/neoforged/neoforge/client/model/data/ModelData;)Lnet/neoforged/neoforge/client/model/data/ModelData;"))
    private ModelData offgrid$viewLoggedConnectors(BakedModel model, BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data, Operation<ModelData> original) {
        return original.call(model, ConnectionView.of(level, state, pos), pos, state, data);
    }
}
//?}
