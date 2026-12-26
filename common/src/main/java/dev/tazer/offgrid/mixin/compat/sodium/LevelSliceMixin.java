//? if >=1.21 {
package dev.tazer.offgrid.mixin.compat.sodium;

import dev.tazer.offgrid.platform.condition.IfModPresent;
import dev.tazer.offgrid.world.OffgridLevel;
import dev.tazer.offgrid.world.OffgridLevelHolder;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@IfModPresent("sodium")
@Mixin(LevelSlice.class)
public abstract class LevelSliceMixin implements OffgridLevelHolder {

    @Shadow
    @Final
    private ClientLevel level;

    @Override
    @Nullable
    public OffgridLevel offgrid$getOffgridLevel() {
        return OffgridLevel.find(this.level);
    }
}
//?}
