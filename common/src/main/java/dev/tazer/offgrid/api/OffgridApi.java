package dev.tazer.offgrid.api;

import dev.tazer.offgrid.slab.MixedSlabBlock;
import dev.tazer.offgrid.slab.MixedSlabs;
import dev.tazer.offgrid.world.*;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BiConsumer;

public class OffgridApi {

    public static List<? extends OverlayBlock> getOverlays(BlockGetter level, BlockPos pos) {
        Cell cell = OffgridLevel.findCell(level, pos);
        return cell == null ? List.of() : cell.overlays();
    }

    @Nullable
    public static OverlayBlock getOverlay(BlockGetter level, BlockPos pos, int id) {
        Cell cell = OffgridLevel.findCell(level, pos);
        return cell == null ? null : cell.find(id);
    }

    @Nullable
    public static OverlayBlock getOverlay(BlockGetter level, HitResult target) {
        return target instanceof OverlayHitResult hit ? getOverlay(level, hit.getBlockPos(), hit.getOverlayId()) : null;
    }

    public static void forEachOverlay(LevelChunk chunk, BiConsumer<BlockPos, OverlayBlock> action) {
        OffgridChunk data = OffgridLevel.of(chunk.getLevel()).getChunk(chunk.getPos().toLong());
        if (data == null) return;

        for (Long2ObjectMap.Entry<Cell> entry : data.getCells().long2ObjectEntrySet()) {
            BlockPos pos = BlockPos.of(entry.getLongKey());

            for (Overlay overlay : entry.getValue().overlays()) {
                action.accept(pos, overlay);
            }
        }
    }

    public static void forEachOverlay(Level level, SectionPos section, BiConsumer<BlockPos, OverlayBlock> action) {
        OffgridChunk data = OffgridLevel.of(level).getChunk(ChunkPos.asLong(section.x(), section.z()));
        if (data == null || !data.hasCellsInSection(section.y())) return;

        for (Long2ObjectMap.Entry<Cell> entry : data.getCells().long2ObjectEntrySet()) {
            BlockPos pos = BlockPos.of(entry.getLongKey());

            if (SectionPos.blockToSectionCoord(pos.getY()) == section.y()) {
                for (Overlay overlay : entry.getValue().overlays()) {
                    action.accept(pos, overlay);
                }
            }
        }
    }

    public static Vec3 getOffset(BlockGetter level, BlockPos pos) {
        OverlayContext.Frame frame = OverlayContext.at(level, pos);
        if (frame != null && frame.getOverlay() != null) return frame.getOverlay().getOffset();
        Vec3 offset = Offsets.at(level, pos);

        return offset == null ? Vec3.ZERO : offset;
    }

    public static Vec3 getOffset(BlockEntity blockEntity) {
        Overlay overlay = ((OverlayBlockEntity) blockEntity).offgrid$getOverlay();
        if (overlay != null) return overlay.getOffset();
        Vec3 offset = blockEntity.getLevel() == null ? null : Offsets.at(blockEntity.getLevel(), blockEntity.getBlockPos());

        return offset == null ? Vec3.ZERO : offset;
    }

    public static boolean runAs(Level level, BlockPos pos, OverlayBlock overlay, Runnable action) {
        if (!(overlay instanceof Overlay stored) || !OffgridLevel.of(level).contains(pos, stored)) return false;
        OverlayContext.run(level, pos, stored, action);

        return true;
    }

    @Nullable
    public static OverlayBlock getRunning() {
        OverlayContext.Frame frame = OverlayContext.current();
        return frame == null ? null : frame.getOverlay();
    }

    @Nullable
    public static BlockPos getRunningPos() {
        OverlayContext.Frame frame = OverlayContext.current();
        return frame == null ? null : frame.getHost();
    }

    public static void runEffects(BlockGetter level, BlockPos pos, Runnable action) {
        EffectOffset.run(getOffset(level, pos), action);
    }

    public static boolean isMixedSlab(BlockState state) {
        return state.getBlock() instanceof MixedSlabBlock;
    }

    @Nullable
    public static BlockState getSlabHalf(BlockGetter level, BlockPos pos, Vec3 location) {
        BlockState state = level.getBlockState(pos);
        return isMixedSlab(state) ? MixedSlabs.half(level, pos, MixedSlabs.targetsSecond(location, pos, state.getValue(MixedSlabBlock.AXIS))) : null;
    }

    public static void setSlabHalf(Level level, BlockPos pos, Vec3 location, BlockState half) {
        BlockState state = level.getBlockState(pos);
        if (isMixedSlab(state)) {
            MixedSlabs.replaceHalf(level, pos, MixedSlabs.targetsSecond(location, pos, state.getValue(MixedSlabBlock.AXIS)), half);
        }
    }
}
