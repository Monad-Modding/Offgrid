package dev.tazer.offgrid.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.tazer.offgrid.world.SurfaceMounts;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntitySection.class)
public abstract class EntitySectionMixin {

    @WrapOperation(method = "getEntities*", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;intersects(Lnet/minecraft/world/phys/AABB;)Z"))
    private boolean offgrid$findAtHome(AABB box, AABB area, Operation<Boolean> original, @Local(ordinal = 0) EntityAccess access) {
        if (original.call(box, area)) return true;
        return access instanceof Entity entity && SurfaceMounts.isMoved(entity) && original.call(SurfaceMounts.homeBox(entity), area);
    }
}
