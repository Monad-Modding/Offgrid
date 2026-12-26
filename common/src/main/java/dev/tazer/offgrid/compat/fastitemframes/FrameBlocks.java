package dev.tazer.offgrid.compat.fastitemframes;

import dev.tazer.offgrid.world.Placement;
import dev.tazer.offgrid.world.Spot;
import dev.tazer.offgrid.world.SurfaceMounted;
import dev.tazer.offgrid.world.SurfaceMounts;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
//? if >=26 {
/*import fuzs.fastitemframes.common.world.level.block.ItemFrameBlock;
*///?} else {
import fuzs.fastitemframes.world.level.block.ItemFrameBlock;
//?}

public class FrameBlocks {

    public static void convert(ServerLevel level, ItemFrame frame, Runnable original) {
        BlockPos home = frame.getPos();
        if (!level.hasChunkAt(home) || !SurfaceMounts.handles(frame) || !SurfaceMounts.isMoved(frame) && level.isEmptyBlock(home)) {
            original.run();
            return;
        }

        Block block = ItemFrameBlock.BY_ITEM.get(frame instanceof GlowItemFrame ? Items.GLOW_ITEM_FRAME : Items.ITEM_FRAME);
        if (block == null || frame.isRemoved()) return;
        SurfaceMounted mounted = (SurfaceMounted) frame;
        Vec3 offset = mounted.offgrid$getSurfaceOffset();
        BlockState state = block.defaultBlockState().setValue(BlockStateProperties.FACING, frame.getDirection());
        if (!level.isEmptyBlock(home) && !Spot.within(home, state, offset).cell().equals(home)) return;
        mounted.offgrid$setSurfaceOffset(Vec3.ZERO);

        if (!Placement.placeShared(level, home, offset, state, original)) {
            mounted.offgrid$setSurfaceOffset(offset);
        }
    }
}
