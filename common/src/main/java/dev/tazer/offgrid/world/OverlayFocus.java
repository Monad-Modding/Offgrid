package dev.tazer.offgrid.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class OverlayFocus {

    public static void focus(Level level, Player player, BlockPos host, Overlay overlay) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        Long2ObjectOpenHashMap<Focus> next = without(offgrid, player.getUUID());

        if (overlay.getState().hasBlockEntity() || player.containerMenu != player.inventoryMenu) {
            next.put(host.asLong(), new Focus(player.getUUID(), overlay.getId()));
        }

        offgrid.setFocuses(next);
    }

    public static void clear(Level level, Player player) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (offgrid.getFocuses().isEmpty()) return;
        offgrid.setFocuses(without(offgrid, player.getUUID()));
    }

    @Nullable
    public static BlockEntity blockEntityAt(Level level, BlockPos pos) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        Long2ObjectMap<Focus> focuses = offgrid.getFocuses();
        if (focuses.isEmpty()) return null;
        Focus focus = focuses.get(pos.asLong());
        if (focus == null || Scope.get(Scope.FRAME) != null) return null;
        Overlay overlay = offgrid.getOverlay(pos, focus.overlayId());
        return overlay == null ? null : overlay.getBlockEntity();
    }

    public static boolean isUsing(Level level, Player player, BlockPos pos, Block block) {
        Focus focus = OffgridLevel.of(level).getFocuses().get(pos.asLong());
        if (focus == null || !focus.player().equals(player.getUUID())) return false;
        Overlay overlay = OffgridLevel.of(level).getOverlay(pos, focus.overlayId());
        return overlay != null && overlay.getState().is(block) && Players.canReach(player, pos, 4);
    }

    public static boolean isFocused(Level level, BlockPos pos) {
        return OffgridLevel.of(level).getFocuses().containsKey(pos.asLong());
    }

    public static void tick(Level level) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (offgrid.getFocuses().isEmpty()) return;
        Long2ObjectOpenHashMap<Focus> next = null;

        for (Long2ObjectMap.Entry<Focus> entry : offgrid.getFocuses().long2ObjectEntrySet()) {
            BlockPos host = BlockPos.of(entry.getLongKey());
            Focus focus = entry.getValue();
            Player player = level.getPlayerByUUID(focus.player());
            Overlay overlay = offgrid.getOverlay(host, focus.overlayId());
            if (player == null || player.isRemoved() || overlay == null || !Players.canReach(player, host, 4)) {
                if (next == null) {
                    next = new Long2ObjectOpenHashMap<>(offgrid.getFocuses());
                }

                next.remove(entry.getLongKey());
            }
        }

        if (next != null) {
            offgrid.setFocuses(next);
        }
    }

    private static Long2ObjectOpenHashMap<Focus> without(OffgridLevel offgrid, UUID player) {
        Long2ObjectOpenHashMap<Focus> next = new Long2ObjectOpenHashMap<>(offgrid.getFocuses());
        next.values().removeIf(focus -> focus.player().equals(player));
        return next;
    }

    public record Focus(UUID player, int overlayId) {
    }
}
