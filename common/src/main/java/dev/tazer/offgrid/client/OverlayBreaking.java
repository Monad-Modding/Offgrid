package dev.tazer.offgrid.client;

import dev.tazer.offgrid.mixin.client.MultiPlayerGameModeAccessor;
import dev.tazer.offgrid.network.BreakOverlay;
import dev.tazer.offgrid.network.OffgridNetwork;
import dev.tazer.offgrid.platform.Services;
import dev.tazer.offgrid.world.OffgridLevel;
import dev.tazer.offgrid.world.Overlay;
import dev.tazer.offgrid.world.OverlayContext;
import dev.tazer.offgrid.world.OverlayHitResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

public class OverlayBreaking {

    @Nullable
    private static OverlayHitResult target;
    private static float progress;
    private static int ticks;

    @Nullable
    public static OverlayHitResult getTarget() {
        return target;
    }

    public static int getStage() {
        if (target == null || progress <= 0) return -1;
        return Math.min(9, (int) (progress * 10));
    }

    public static boolean isAimingAt(BlockPos host) {
        return Minecraft.getInstance().hitResult instanceof OverlayHitResult hit && hit.getBlockPos().equals(host);
    }

    public static boolean isTarget(BlockPos host, int id) {
        return target != null && target.getBlockPos().equals(host) && target.getOverlayId() == id;
    }

    public static boolean start(OverlayHitResult hit) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null || minecraft.gameMode == null) return false;
        BlockPos host = hit.getBlockPos();
        Overlay overlay = OffgridLevel.of(level).getOverlay(host, hit.getOverlayId());
        if (overlay == null || !mayBreak(minecraft, level, player, host, overlay)) return false;

        if (player.getAbilities().instabuild) {
            if (click(level, player, hit, overlay)) {
                send(host, overlay, BreakOverlay.Phase.FINISH);
                destroy(minecraft, level, host, overlay);
            }

            ((MultiPlayerGameModeAccessor) minecraft.gameMode).offgrid$setDestroyDelay(5);

            return true;
        }

        if (isTarget(host, overlay.getId())) return true;
        minecraft.gameMode.stopDestroyBlock();
        target = hit;
        send(host, overlay, BreakOverlay.Phase.START);

        if (!click(level, player, hit, overlay)) {
            stop();
            return true;
        }

        OverlayContext.run(level, host, overlay, () -> overlay.getState().attack(level, host, player));
        float perTick = OverlayContext.call(level, host, overlay, () -> overlay.getState().getDestroyProgress(player, level, host));
        if (perTick >= 1) {
            send(host, overlay, BreakOverlay.Phase.FINISH);
            destroy(minecraft, level, host, overlay);
            reset();
        }

        return true;
    }

    public static boolean tick(OverlayHitResult hit) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null || minecraft.gameMode == null) return false;
        MultiPlayerGameModeAccessor gameMode = (MultiPlayerGameModeAccessor) minecraft.gameMode;
        int delay = gameMode.offgrid$getDestroyDelay();
        if (delay > 0) {
            gameMode.offgrid$setDestroyDelay(delay - 1);
            return true;
        }

        if (player.getAbilities().instabuild) return start(hit);
        if (!isTarget(hit.getBlockPos(), hit.getOverlayId())) return start(hit);
        BlockPos host = hit.getBlockPos();
        Overlay overlay = OffgridLevel.of(level).getOverlay(host, hit.getOverlayId());
        if (overlay == null) {
            reset();
            return false;
        }

        progress += OverlayContext.call(level, host, overlay, () -> overlay.getState().getDestroyProgress(player, level, host));
        OverlayEffects.hit(level, host, overlay, hit.getDirection());

        if (ticks++ % 4 == 0) {
            OverlayEffects.tap(level, host, overlay);
        }

        if (progress >= 1) {
            send(host, overlay, BreakOverlay.Phase.FINISH);
            destroy(minecraft, level, host, overlay);
            reset();
            gameMode.offgrid$setDestroyDelay(5);
        }

        return true;
    }

    public static void stop() {
        if (target == null) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null) {
            OffgridNetwork.sendToServer(OffgridNetwork.BREAK, new BreakOverlay(target.getBlockPos().asLong(), target.getOverlayId(), BreakOverlay.Phase.ABORT));
        }

        reset();
    }

    private static void reset() {
        target = null;
        progress = 0;
        ticks = 0;
    }

    private static boolean click(ClientLevel level, LocalPlayer player, OverlayHitResult hit, Overlay overlay) {
        return OverlayContext.call(level, hit.getBlockPos(), overlay, () -> Services.PLATFORM.clickBlock(player, hit.getBlockPos(), hit.getDirection()));
    }

    private static boolean mayBreak(Minecraft minecraft, ClientLevel level, LocalPlayer player, BlockPos host, Overlay overlay) {
        if (player.blockActionRestricted(level, host, minecraft.gameMode.getPlayerMode())) return false;
        //? if >=1.21.5 {
        /*return OverlayContext.call(level, host, overlay, () -> player.getMainHandItem().canDestroyBlock(overlay.getState(), level, host, player));
        *///?} else {
        return OverlayContext.call(level, host, overlay, () -> player.getMainHandItem().getItem().canAttackBlock(overlay.getState(), level, host, player));
        //?}
    }

    private static void destroy(Minecraft minecraft, ClientLevel level, BlockPos host, Overlay overlay) {
        OverlayContext.run(level, host, overlay, () -> minecraft.gameMode.destroyBlock(host));
    }

    private static void send(BlockPos host, Overlay overlay, BreakOverlay.Phase phase) {
        OffgridNetwork.sendToServer(OffgridNetwork.BREAK, new BreakOverlay(host.asLong(), overlay.getId(), phase));
    }
}
