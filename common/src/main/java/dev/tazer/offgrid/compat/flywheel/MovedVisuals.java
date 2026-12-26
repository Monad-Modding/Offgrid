//? if <26 {
package dev.tazer.offgrid.compat.flywheel;

import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import dev.tazer.offgrid.client.OverlayBlockEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;

public class MovedVisuals {

    public static void remove(BlockPos pos) {
        ClientLevel level = Minecraft.getInstance().level;
        BlockEntity blockEntity = level == null ? null : level.getBlockEntity(pos);
        if (blockEntity == null || !OverlayBlockEntities.isMoved(blockEntity)) return;
        VisualizationManager manager = VisualizationManager.get(level);
        if (manager != null) {
            manager.blockEntities().queueRemove(blockEntity);
        }
    }
}
//?}
