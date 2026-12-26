package dev.tazer.offgrid.api;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public interface OverlayBlock {

    int getId();

    BlockState getState();

    Vec3 getOffset();

    @Nullable
    BlockEntity getBlockEntity();
}
