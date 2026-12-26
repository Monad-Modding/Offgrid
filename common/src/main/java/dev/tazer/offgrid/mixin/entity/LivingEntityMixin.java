package dev.tazer.offgrid.mixin.entity;

import com.llamalad7.mixinextras.sugar.Local;
import dev.tazer.offgrid.world.Offsets;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin extends Entity {

    private LivingEntityMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    //? if >=26.3 {
    /*@Inject(method = "setPosToBed(DLnet/minecraft/core/BlockPos;)V", at = @At("TAIL"))
    *///?} else {
    @Inject(method = "setPosToBed", at = @At("TAIL"))
    //?}
    private void offgrid$lieOnBed(CallbackInfo ci, @Local(argsOnly = true) BlockPos pos) {
        Vec3 offset = Offsets.at(this.level(), pos);
        if (offset != null) {
            this.setPos(this.getX() + offset.x, this.getY() + offset.y, this.getZ() + offset.z);
        }
    }
}
