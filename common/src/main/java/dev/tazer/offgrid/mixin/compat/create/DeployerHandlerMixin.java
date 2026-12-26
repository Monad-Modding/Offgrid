//? if <26 {
package dev.tazer.offgrid.mixin.compat.create;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.kinetics.deployer.DeployerHandler;
import dev.tazer.offgrid.platform.condition.IfModPresent;
import dev.tazer.offgrid.world.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@IfModPresent("create")
@Mixin(DeployerHandler.class)
public abstract class DeployerHandlerMixin {

    @WrapOperation(method = "activate", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/kinetics/deployer/DeployerHandler;activateInner", remap = false), remap = false)
    private static void offgrid$transactUse(@Coerce Player deployer, Vec3 from, BlockPos pos, Vec3 reach, @Coerce Enum<?> mode, Operation<Void> original) {
        if (!mode.name().equals("USE")) {
            original.call(deployer, from, pos, reach, mode);
            return;
        }

        Transaction.run(deployer, deployer.level(), pos, () -> {
            original.call(deployer, from, pos, reach, mode);
            return InteractionResult.PASS;
        });
    }
}
//?}
