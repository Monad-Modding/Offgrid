package dev.tazer.offgrid.api.client;

import dev.tazer.offgrid.client.ClientCells;
import net.minecraft.core.BlockPos;

import java.util.function.Consumer;

public class OffgridClientApi {

    public static void onChange(Consumer<BlockPos> listener) {
        ClientCells.addDirtyListener(listener);
    }
}
