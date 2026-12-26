package dev.tazer.offgrid.mixin.world;

import dev.tazer.offgrid.world.OffgridLevel;
import dev.tazer.offgrid.world.OffgridLevelHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(PathNavigationRegion.class)
public abstract class PathNavigationRegionMixin implements OffgridLevelHolder {

    @Shadow
    @Final
    protected Level level;

    @Override
    @Nullable
    public OffgridLevel offgrid$getOffgridLevel() {
        return OffgridLevel.find(this.level);
    }
}
