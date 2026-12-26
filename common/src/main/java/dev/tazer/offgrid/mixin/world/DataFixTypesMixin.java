package dev.tazer.offgrid.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.datafixers.DataFixer;
import dev.tazer.offgrid.world.SavedCells;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.datafix.DataFixTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DataFixTypes.class)
public abstract class DataFixTypesMixin {

    @ModifyReturnValue(method = "update(Lcom/mojang/datafixers/DataFixer;Lnet/minecraft/nbt/CompoundTag;II)Lnet/minecraft/nbt/CompoundTag;", at = @At("RETURN"))
    private CompoundTag offgrid$updateCells(CompoundTag updated, DataFixer fixer, CompoundTag tag, int from, int to) {
        return from < to ? new SavedCells(fixer, from, to).update((DataFixTypes) (Object) this, updated) : updated;
    }
}
