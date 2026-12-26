//? if <26 {
package dev.tazer.offgrid.client;

import dev.tazer.offgrid.world.Connections;
import dev.tazer.offgrid.world.OffgridLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

public record ConnectionView(BlockAndTintGetter level, BlockState state, BlockPos pos) implements BlockAndTintGetter {

    public static BlockAndTintGetter of(BlockAndTintGetter level, BlockState state, BlockPos pos) {
        if (!Connections.isConnector(state)) return level;
        OffgridLevel offgrid = OffgridLevel.find(level);
        return offgrid == null || offgrid.isEmpty() ? level : new ConnectionView(level, state, pos);
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        if (pos.equals(this.pos)) return this.state;
        BlockState logged = Connections.loggedAt(this.level, pos, true);
        return logged == null ? this.level.getBlockState(pos) : logged;
    }

    @Override
    @Nullable
    public BlockEntity getBlockEntity(BlockPos pos) {
        return this.level.getBlockEntity(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return this.level.getFluidState(pos);
    }

    @Override
    public float getShade(Direction direction, boolean shade) {
        return this.level.getShade(direction, shade);
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return this.level.getLightEngine();
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        return this.level.getBlockTint(pos, resolver);
    }

    @Override
    public int getHeight() {
        return this.level.getHeight();
    }

    @Override
    public int getMinBuildHeight() {
        return this.level.getMinBuildHeight();
    }
}
//?}
