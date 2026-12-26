package dev.tazer.offgrid.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
//? if >=26 {
/*import net.minecraft.world.attribute.EnvironmentAttributeReader;
*///?}
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.BlockGetter;
//? if <26 {
import net.minecraft.world.level.ColorResolver;
//?}
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
//? if <26.4 {
import net.minecraft.world.level.biome.BiomeManager;
//?}
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
//? if >=1.21 {
import net.minecraft.world.level.chunk.status.ChunkStatus;
//?} else {
/*import net.minecraft.world.level.chunk.ChunkStatus;
*///?}
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class LonePlace implements LevelReader {

    public static final BlockPos CENTRE = new BlockPos(0, 64, 0);

    @Nullable
    private BlockPos support;
    private BlockState holder = Blocks.STONE.defaultBlockState();
    private boolean read;

    public void put(@Nullable Direction side) {
        this.support = side == null ? null : CENTRE.relative(side);
    }

    public void put(Direction side, BlockState state) {
        this.put(side);
        this.holder = state;
    }

    public boolean isRead() {
        return this.read;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        if (!pos.equals(this.support)) return Blocks.AIR.defaultBlockState();

        this.read = true;
        return this.holder;
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return this.getBlockState(pos).getFluidState();
    }

    @Override
    @Nullable
    public BlockEntity getBlockEntity(BlockPos pos) {
        return null;
    }

    @Override
    @Nullable
    public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean required) {
        return null;
    }

    @Override
    public boolean hasChunk(int x, int z) {
        return true;
    }

    @Override
    public int getHeight(Heightmap.Types type, int x, int z) {
        return 64;
    }

    @Override
    public int getHeight() {
        return 384;
    }

    //? if >=1.21.2 {
    /*@Override
    public int getMinY() {
        return -64;
    }
    *///?} else {
    @Override
    public int getMinBuildHeight() {
        return -64;
    }
    //?}

    @Override
    public int getSkyDarken() {
        return 0;
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
        return 0;
    }

    @Override
    public int getRawBrightness(BlockPos pos, int amount) {
        return 0;
    }

    //? if <26.4 {
    @Override
    public BiomeManager getBiomeManager() {
        return new BiomeManager(this, 0);
    }

    @Override
    @Nullable
    public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
        return null;
    }
    //?} else {
    /*@Override
    @Nullable
    public Holder<Biome> getUncachedBiome(int x, int y, int z) {
        return null;
    }
    *///?}

    @Override
    public boolean isClientSide() {
        return false;
    }

    @Override
    public int getSeaLevel() {
        return 63;
    }

    @Override
    @Nullable
    public DimensionType dimensionType() {
        return null;
    }

    @Override
    public RegistryAccess registryAccess() {
        return RegistryAccess.EMPTY;
    }

    @Override
    public FeatureFlagSet enabledFeatures() {
        return FeatureFlags.DEFAULT_FLAGS;
    }

    //? if >=26 {
    /*@Override
    public EnvironmentAttributeReader environmentAttributes() {
        return EnvironmentAttributeReader.EMPTY;
    }
    *///?} else {
    @Override
    public float getShade(Direction direction, boolean shaded) {
        return 1;
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        return -1;
    }
    //?}

    @Override
    @Nullable
    public LevelLightEngine getLightEngine() {
        return null;
    }

    @Override
    public WorldBorder getWorldBorder() {
        return new WorldBorder();
    }

    @Override
    @Nullable
    public BlockGetter getChunkForCollisions(int x, int z) {
        return this;
    }

    @Override
    public List<VoxelShape> getEntityCollisions(@Nullable Entity entity, AABB box) {
        return List.of();
    }
}
