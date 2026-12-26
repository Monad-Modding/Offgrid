package dev.tazer.offgrid.world;

import dev.tazer.offgrid.Offgrid;
import dev.tazer.offgrid.network.OffgridNetwork;
import dev.tazer.offgrid.network.OverlayEvent;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.ScheduledTick;
import org.jetbrains.annotations.Nullable;
//? if >=26 {
/*import net.minecraft.world.level.gamerules.GameRules;
*///?} else {
import net.minecraft.world.level.GameRules;
//?}

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

public class OverlayTicker {

    public static void tickServer(ServerLevel level) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        runSyncs(offgrid);

        if (!offgrid.isEmpty()) {
            tickOverlays(level, offgrid, randomTickSpeed(level));
            runScheduledTicks(level, offgrid);
        }

        runEvents(level, offgrid);
        runUncovers(level, offgrid);
        runPromotions(level, offgrid);
        runRevalidations(level, offgrid);
        runUndersides(level, offgrid);
        SurfaceMounts.recheck(level);
        Interactions.tickDestruction(level);
    }

    public static void tickClient(Level level) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (offgrid.isEmpty()) return;
        tickOverlays(level, offgrid, 0);
    }

    public static void schedule(ServerLevel level, BlockPos host, Overlay overlay, long trigger) {
        OffgridLevel offgrid = OffgridLevel.of(level);
        OffgridChunk data = offgrid.getData(host);
        if (data == null || !data.schedule(host.asLong(), overlay.getId(), trigger)) return;
        offgrid.markUnsaved(host);
        offgrid.getTasks().getTicks().add(new LevelTasks.PendingTick(trigger, host.asLong(), overlay.getId()));
    }

    public static boolean reroute(LevelTicks<?> ticks, ScheduledTick<?> tick) {
        OverlayContext.Frame frame = OverlayContext.current();
        if (frame == null) return false;
        if (frame.getOverlay() == null) return false;
        if (!(frame.getLevel() instanceof ServerLevel level)) return false;
        if (!frame.getHost().equals(tick.pos())) return false;
        if (level.getBlockTicks() != ticks && level.getFluidTicks() != ticks) return false;

        if (tick.type() instanceof Block) {
            schedule(level, frame.getHost(), frame.getOverlay(), tick.triggerTick());
        }

        return true;
    }

    public static void restore(ServerLevel level, OffgridChunk data) {
        OffgridLevel offgrid = OffgridLevel.of(level);

        for (OffgridChunk.ScheduledTick tick : data.getTicks()) {
            offgrid.getTasks().getTicks().add(new LevelTasks.PendingTick(tick.trigger(), tick.pos(), tick.id()));
        }
    }

    public static void queueEvent(ServerLevel level, BlockPos host, Overlay overlay, Block block, int type, int param) {
        OffgridLevel.of(level).getTasks().getEvents().add(new LevelTasks.PendingEvent(host.immutable(), overlay.getId(), block, type, param));
    }

    private static int randomTickSpeed(ServerLevel level) {
        //? if >=26 {
        /*return level.getGameRules().get(GameRules.RANDOM_TICK_SPEED);
        *///?} else {
        return level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
        //?}
    }

    private static boolean randomTicksIn(ServerLevel level, long chunkKey) {
        //? if >=26 {
        /*return level.canSpawnEntitiesInChunk(ChunkPos.unpack(chunkKey));
        *///?} else {
        return level.isNaturalSpawningAllowed(new ChunkPos(chunkKey));
        //?}
    }

    private static void tickOverlays(Level level, OffgridLevel offgrid, int randomSpeed) {
        List<Job> jobs = new ArrayList<>();

        for (Long2ObjectMap.Entry<OffgridChunk> chunkEntry : offgrid.getChunks().long2ObjectEntrySet()) {
            List<OffgridChunk.TickingOverlay> ticking = chunkEntry.getValue().getTicking();
            long chunkKey = chunkEntry.getLongKey();
            if (ticking.isEmpty() || !level.shouldTickBlocksAt(chunkKey)) {
                continue;
            }

            boolean randomChunk = randomSpeed > 0 && level instanceof ServerLevel serverLevel && randomTicksIn(serverLevel, chunkKey);

            for (OffgridChunk.TickingOverlay entry : ticking) {
                BlockPos host = entry.host();
                Overlay overlay = entry.overlay();
                BlockState state = overlay.getState();
                boolean random = randomChunk && state.isRandomlyTicking() && level.getRandom().nextInt(4096) < randomSpeed && isPlayerNear(level, host);
                BlockEntityTicker<BlockEntity> ticker = null;

                if (state.hasBlockEntity()) {
                    overlay.materialize(level, host);
                    ticker = overlay.getTicker(level);
                }

                if (random || ticker != null) {
                    jobs.add(new Job(host, overlay, random, ticker));
                }
            }
        }

        for (Job job : jobs) {
            run(level, job);
        }
    }

    private static boolean isPlayerNear(Level level, BlockPos host) {
        return level.hasNearbyAlivePlayer(host.getX() + 0.5, SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(host.getY())) + 8, host.getZ() + 0.5, 128);
    }

    private static void run(Level level, Job job) {
        Overlay overlay = job.overlay();
        OffgridLevel offgrid = OffgridLevel.of(level);
        if (!offgrid.contains(job.host(), overlay)) return;
        OverlayContext.Frame frame = OverlayContext.push(level, job.host(), overlay);

        try {
            BlockEntity blockEntity = overlay.getBlockEntity();
            if (job.ticker() != null && blockEntity != null && !blockEntity.isRemoved()) {
                job.ticker().tick(level, job.host(), overlay.getState(), blockEntity);
            }

            if (job.random() && level instanceof ServerLevel serverLevel && offgrid.contains(job.host(), overlay)) {
                overlay.getState().randomTick(serverLevel, job.host(), serverLevel.getRandom());
            }
        } catch (RuntimeException e) {
            overlay.stopTicking();
            Offgrid.LOGGER.error("Overlay {} at {} failed to tick and will no longer tick", overlay.getState(), job.host(), e);
        } finally {
            OverlayContext.pop(frame);
        }
    }

    private static void runScheduledTicks(ServerLevel level, OffgridLevel offgrid) {
        PriorityQueue<LevelTasks.PendingTick> queue = offgrid.getTasks().getTicks();
        long now = level.getGameTime();
        List<LevelTasks.PendingTick> due = new ArrayList<>();

        while (!queue.isEmpty() && queue.peek().trigger() <= now) {
            due.add(queue.poll());
        }

        for (LevelTasks.PendingTick tick : due) {
            BlockPos host = BlockPos.of(tick.pos());
            OffgridChunk data = offgrid.getChunk(ChunkPos.asLong(host.getX() >> 4, host.getZ() >> 4));
            if (data == null || !data.getTicks().contains(new OffgridChunk.ScheduledTick(tick.pos(), tick.id(), tick.trigger()))) {
                continue;
            }

            data.unschedule(tick.pos(), tick.id());
            Overlay overlay = offgrid.getOverlay(host, tick.id());
            if (overlay == null) {
                continue;
            }

            OverlayContext.run(level, host, overlay, () -> overlay.getState().tick(level, host, level.getRandom()));
        }
    }

    private static void runEvents(ServerLevel level, OffgridLevel offgrid) {
        int budget = 4096;
        while (!offgrid.getTasks().getEvents().isEmpty() && budget-- > 0) {
            LevelTasks.PendingEvent event = offgrid.getTasks().getEvents().poll();
            Overlay overlay = offgrid.getOverlay(event.host(), event.id());
            if (overlay == null || !overlay.getState().is(event.block()) || !level.shouldTickBlocksAt(ChunkPos.asLong(event.host().getX() >> 4, event.host().getZ() >> 4))) {
                continue;
            }

            boolean fired = OverlayContext.call(level, event.host(), overlay, () -> overlay.getState().triggerEvent(level, event.host(), event.type(), event.param()));
            if (fired) {
                offgrid.sendTracking(event.host(), OffgridNetwork.EVENT, new OverlayEvent(event.host().asLong(), event.id(), event.type(), event.param()));
            }
        }
    }

    private static void runRevalidations(ServerLevel level, OffgridLevel offgrid) {
        LongLinkedOpenHashSet revalidations = offgrid.getTasks().getRevalidations();
        if (revalidations.isEmpty()) return;
        long[] pending = revalidations.toLongArray();
        revalidations.clear();

        for (long packed : pending) {
            BlockPos pos = BlockPos.of(packed);
            if (level.hasChunkAt(pos)) {
                Overlays.recheckAt(level, pos);
            }
        }
    }

    private static void runSyncs(OffgridLevel offgrid) {
        LongLinkedOpenHashSet syncs = offgrid.getTasks().getSyncs();
        LongLinkedOpenHashSet due = offgrid.getTasks().getDueSyncs();

        for (long packed : due) {
            offgrid.sync(BlockPos.of(packed));
        }

        due.clear();
        due.addAll(syncs);
        syncs.clear();
    }

    private static void runUndersides(ServerLevel level, OffgridLevel offgrid) {
        LongLinkedOpenHashSet undersides = offgrid.getTasks().getUndersides();
        if (undersides.isEmpty()) return;
        long[] pending = undersides.toLongArray();
        undersides.clear();

        for (long packed : pending) {
            BlockPos pos = BlockPos.of(packed);
            if (level.hasChunkAt(pos)) {
                Layers.settleUnderside(level, pos);
            }
        }
    }

    private static void runUncovers(ServerLevel level, OffgridLevel offgrid) {
        LongLinkedOpenHashSet uncovers = offgrid.getTasks().getUncovers();
        if (uncovers.isEmpty()) return;
        long[] pending = uncovers.toLongArray();
        uncovers.clear();

        for (long packed : pending) {
            BlockPos pos = BlockPos.of(packed);
            if (level.hasChunkAt(pos)) {
                Covers.uncover(level, pos);
            }
        }
    }

    private static void runPromotions(ServerLevel level, OffgridLevel offgrid) {
        LongLinkedOpenHashSet promotions = offgrid.getTasks().getPromotions();
        if (promotions.isEmpty()) return;
        long[] pending = promotions.toLongArray();
        promotions.clear();

        for (long packed : pending) {
            BlockPos pos = BlockPos.of(packed);
            if (level.hasChunkAt(pos) && offgrid.hasOverlays(pos)) {
                Overlays.promote(level, pos);
            }
        }
    }

    public record Job(BlockPos host, Overlay overlay, boolean random, @Nullable BlockEntityTicker<BlockEntity> ticker) {
    }
}
