package dev.tazer.offgrid.world;

import dev.tazer.offgrid.OffgridSettings;
import dev.tazer.offgrid.OffgridTags;
import dev.tazer.offgrid.compat.portals.ImmersivePortals;
import dev.tazer.offgrid.network.*;
import dev.tazer.offgrid.platform.Services;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;

public class OffgridLevel {

    private static final int[] NONE = new int[0];

    private static BiConsumer<Level, BlockPos> clientListener = (level, pos) -> {
    };

    private final Level level;
    private final LevelTasks tasks = new LevelTasks();
    private final Long2ObjectOpenHashMap<MovingCellEntry> movingCells = new Long2ObjectOpenHashMap<>();

    private volatile Long2ObjectOpenHashMap<OffgridChunk> chunks = new Long2ObjectOpenHashMap<>();
    private volatile Long2ObjectMap<OverlayFocus.Focus> focuses = Long2ObjectMaps.emptyMap();

    public OffgridLevel(Level level) {
        this.level = level;
    }

    public static OffgridLevel of(Level level) {
        return ((OffgridLevelHolder) level).offgrid$getOffgridLevel();
    }

    @Nullable
    public static OffgridLevel find(@Nullable BlockGetter getter) {
        return getter instanceof OffgridLevelHolder holder ? holder.offgrid$getOffgridLevel() : null;
    }

    @Nullable
    public static Cell findCell(@Nullable BlockGetter getter, BlockPos pos) {
        OffgridLevel offgrid = find(getter);
        return offgrid == null ? null : offgrid.getCell(pos);
    }

    public static boolean hasCell(@Nullable BlockGetter getter, int x, int y, int z) {
        OffgridLevel offgrid = find(getter);
        return offgrid != null && offgrid.getCell(x, y, z) != null;
    }

    public static boolean hasCellsInSection(ChunkAccess chunk, int sectionIndex) {
        if (chunk instanceof LevelChunk levelChunk) {
            OffgridChunk data = of(levelChunk.getLevel()).getChunk(chunk.getPos().toLong());
            return data != null && data.hasCellsInSection(chunk.getSectionYFromSectionIndex(sectionIndex));
        }

        return false;
    }

    public static void setClientListener(BiConsumer<Level, BlockPos> listener) {
        clientListener = listener;
    }

    public LevelTasks getTasks() {
        return this.tasks;
    }

    public boolean isEmpty() {
        return this.chunks.isEmpty();
    }

    public Long2ObjectMap<OffgridChunk> getChunks() {
        return Long2ObjectMaps.unmodifiable(this.chunks);
    }

    @Nullable
    public OffgridChunk getChunk(long chunkKey) {
        return this.chunks.get(chunkKey);
    }

    @Nullable
    public Cell getCell(BlockPos pos) {
        return this.getCell(pos.getX(), pos.getY(), pos.getZ());
    }

    @Nullable
    public Cell getCell(long pos) {
        return this.getCell(BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos));
    }

    @Nullable
    public Cell getCell(int x, int y, int z) {
        Long2ObjectOpenHashMap<OffgridChunk> current = this.chunks;
        if (current.isEmpty()) return null;
        OffgridChunk chunk = current.get(ChunkPos.asLong(x >> 4, z >> 4));
        return chunk == null ? null : chunk.get(BlockPos.asLong(x, y, z));
    }

    public boolean hasCellsIn(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        Long2ObjectOpenHashMap<OffgridChunk> current = this.chunks;
        if (current.isEmpty()) return false;

        for (int x = minX >> 4; x <= maxX >> 4; x++) {
            for (int z = minZ >> 4; z <= maxZ >> 4; z++) {
                OffgridChunk chunk = current.get(ChunkPos.asLong(x, z));
                if (chunk != null && chunk.hasCellsBetween(minY >> 4, maxY >> 4)) return true;
            }
        }

        return false;
    }

    public List<Overlay> getOverlays(BlockPos pos) {
        Cell cell = this.getCell(pos);
        return cell == null ? List.of() : cell.overlays();
    }

    public boolean hasOverlays(BlockPos pos) {
        Cell cell = this.getCell(pos);
        return cell != null && cell.hasOverlays();
    }

    @Nullable
    public Overlay getOverlay(BlockPos pos, int id) {
        Cell cell = this.getCell(pos);
        return cell == null ? null : cell.find(id);
    }

    public boolean contains(BlockPos pos, Overlay overlay) {
        return this.getOverlay(pos, overlay.getId()) == overlay;
    }

    public boolean hasRoom(BlockPos pos) {
        if (this.getRealState(pos).is(OffgridTags.NO_OVERLAYS)) return false;
        List<Overlay> overlays = this.getOverlays(pos);
        if (overlays.size() >= OffgridSettings.of(this.level).maxOverlays()) return false;

        for (Overlay overlay : overlays) {
            if (overlay.getState().is(OffgridTags.NO_OVERLAYS)) return false;
        }

        return true;
    }

    public BlockState getRealState(BlockPos pos) {
        LevelChunk chunk = this.getLoadedChunk(pos);
        return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos);
    }

    @Nullable
    private LevelChunk getLoadedChunk(BlockPos pos) {
        return this.level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
    }

    @Nullable
    public OffgridChunk getData(BlockPos pos) {
        OffgridChunk tracked = this.getChunk(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
        if (tracked != null) return tracked;
        LevelChunk chunk = this.getLoadedChunk(pos);
        return chunk == null ? null : Services.PLATFORM.getChunkData(chunk);
    }

    @Nullable
    public OffgridChunk getOrCreateData(BlockPos pos) {
        OffgridChunk tracked = this.getChunk(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
        if (tracked != null) return tracked;
        LevelChunk chunk = this.getLoadedChunk(pos);
        return chunk == null ? null : Services.PLATFORM.getOrCreateChunkData(chunk);
    }

    public synchronized OffgridChunk getDetachedChunk(long chunkKey) {
        OffgridChunk chunk = this.chunks.get(chunkKey);
        if (chunk != null) return chunk;
        OffgridChunk created = new OffgridChunk();
        this.put(chunkKey, created);

        return created;
    }

    public boolean update(BlockPos pos, UnaryOperator<Cell> change) {
        return this.update(pos, change, true, NONE);
    }

    public boolean updateSilently(BlockPos pos, UnaryOperator<Cell> change) {
        return this.update(pos, change, false, NONE);
    }

    public void remove(BlockPos pos, Overlay overlay, boolean effects) {
        this.update(pos, cell -> cell.without(overlay), true, effects ? new int[]{overlay.getId()} : NONE);
    }

    public void changeState(BlockPos pos, Overlay overlay, BlockState state) {
        BlockState previous = overlay.getState();
        BlockEntity blockEntity = overlay.getBlockEntity();
        overlay.setState(state);
        OverlayContext.run(this.level, pos, overlay, () -> {
            BlockStates.removed(previous, this.level, pos, state, blockEntity);
            BlockStates.placed(state, this.level, pos, previous);
        });

        if (state.hasBlockEntity()) {
            overlay.materialize(this.level, pos);
        }

        this.update(pos, cell -> Cell.of(cell.offset(), cell.overlays()));
    }

    private boolean update(BlockPos pos, UnaryOperator<Cell> change, boolean notify, int[] broken) {
        LevelChunk chunk = this.getLoadedChunk(pos);
        if (chunk == null) return false;
        OffgridChunk data = Services.PLATFORM.getOrCreateChunkData(chunk);
        long key = pos.asLong();
        Cell before = data.getOrEmpty(key);
        Cell after = change.apply(before);
        if (after == before) return false;
        data.put(key, after);
        chunk.setUnsaved(true);
        this.put(chunk.getPos().toLong(), data);

        if (before.light() != after.light()) {
            this.level.getChunkSource().getLightEngine().checkBlock(pos);
        }

        if (!(this.level instanceof ServerLevel serverLevel)) {
            clientListener.accept(this.level, pos);
            return true;
        }

        this.tasks.getMountChanges().add(key);

        if (notify && before.offset() != null && after.offset() == null) {
            this.tasks.getSyncs().add(key);
        } else if (notify) {
            this.sync(pos, after, broken);
        }

        if (!after.isEmpty()) {
            Covers.queue(serverLevel, pos);
        }

        return true;
    }

    public void markUnsaved(BlockPos pos) {
        LevelChunk chunk = this.getLoadedChunk(pos);
        if (chunk != null) {
            chunk.setUnsaved(true);
        }
    }

    public void sync(BlockPos pos) {
        Cell cell = this.getCell(pos);
        this.sync(pos, cell == null ? Cell.EMPTY : cell, NONE);
    }

    private void sync(BlockPos pos, Cell cell, int[] broken) {
        this.sendTracking(pos, OffgridNetwork.CELL, new CellSync(this.snapshot(pos.asLong(), cell), broken));
    }

    public void sendCell(ServerPlayer player, BlockPos pos) {
        Cell cell = this.getCell(pos);
        this.send(player, OffgridNetwork.CELL, new CellSync(this.snapshot(pos.asLong(), cell == null ? Cell.EMPTY : cell), NONE));
    }

    public void sendChunk(ServerPlayer player, LevelChunk chunk) {
        ChunkSync packet = this.snapshot(chunk);
        if (packet != null) {
            this.send(player, OffgridNetwork.CHUNK, packet);
        }
    }

    public <T> void sendTracking(BlockPos pos, PacketType<T> type, T packet) {
        for (ServerPlayer player : this.getPlayersTracking(pos)) {
            this.send(player, type, packet);
        }
    }

    private <T> void send(ServerPlayer player, PacketType<T> type, T packet) {
        ImmersivePortals.sending((ServerLevel) this.level, player, () -> OffgridNetwork.sendToPlayer(player, type, packet));
    }

    public List<ServerPlayer> getPlayersTracking(BlockPos pos) {
        ServerLevel serverLevel = (ServerLevel) this.level;
        if (ImmersivePortals.isLoaded()) return ImmersivePortals.viewers(serverLevel, pos);
        //? if >=26 {
        /*return serverLevel.getChunkSource().chunkMap.getPlayers(ChunkPos.containing(pos), false);
        *///?} else {
        return serverLevel.getChunkSource().chunkMap.getPlayers(new ChunkPos(pos), false);
        //?}
    }

    @Nullable
    public ChunkSync snapshot(LevelChunk chunk) {
        OffgridChunk data = Services.PLATFORM.getChunkData(chunk);
        if (data == null || data.getCells().isEmpty()) return null;
        List<CellData> cells = new ArrayList<>(data.getCells().size());

        for (Long2ObjectMap.Entry<Cell> entry : data.getCells().long2ObjectEntrySet()) {
            cells.add(this.snapshot(entry.getLongKey(), entry.getValue()));
        }

        return new ChunkSync(chunk.getPos().toLong(), cells);
    }

    private CellData snapshot(long pos, Cell cell) {
        BlockPos host = BlockPos.of(pos);
        List<OverlayData> overlays = new ArrayList<>(cell.overlays().size());

        for (Overlay overlay : cell.overlays()) {
            BlockEntity blockEntity = overlay.materialize(this.level, host);
            CompoundTag tag = blockEntity == null ? null : BlockEntities.updateTag(blockEntity, this.level.registryAccess());
            overlays.add(new OverlayData(overlay.getId(), overlay.getState(), overlay.getOffset(), tag));
        }

        return new CellData(pos, cell.offset(), overlays);
    }

    public void track(LevelChunk chunk) {
        OffgridChunk data = Services.PLATFORM.getChunkData(chunk);
        if (data != null && !data.isEmpty()) {
            this.put(chunk.getPos().toLong(), data);
        }
    }

    public void untrack(LevelChunk chunk) {
        OffgridChunk data = Services.PLATFORM.getChunkData(chunk);
        if (data == null) return;
        this.drop(chunk.getPos().toLong(), data);

        for (Cell cell : data.getCells().values()) {
            for (Overlay overlay : cell.overlays()) {
                if (overlay.getBlockEntity() != null) {
                    overlay.saveBlockEntity();
                    overlay.discardBlockEntity();
                }
            }
        }
    }

    private synchronized void put(long chunkKey, OffgridChunk chunk) {
        if (this.chunks.get(chunkKey) == chunk) return;
        Long2ObjectOpenHashMap<OffgridChunk> next = new Long2ObjectOpenHashMap<>(this.chunks);
        next.put(chunkKey, chunk);
        this.chunks = next;
    }

    private synchronized void drop(long chunkKey, OffgridChunk chunk) {
        if (this.chunks.get(chunkKey) != chunk) return;
        Long2ObjectOpenHashMap<OffgridChunk> next = new Long2ObjectOpenHashMap<>(this.chunks);
        next.remove(chunkKey);
        this.chunks = next;
    }

    public synchronized void clear() {
        this.chunks = new Long2ObjectOpenHashMap<>();
        this.focuses = Long2ObjectMaps.emptyMap();
        this.tasks.clear();
    }

    public Long2ObjectMap<OverlayFocus.Focus> getFocuses() {
        return this.focuses;
    }

    public synchronized void setFocuses(Long2ObjectMap<OverlayFocus.Focus> focuses) {
        this.focuses = focuses.isEmpty() ? Long2ObjectMaps.emptyMap() : Long2ObjectMaps.unmodifiable(focuses);
    }

    public void putMovingCell(long pos, AssembledCell cell, long time) {
        this.movingCells.values().removeIf(entry -> time - entry.time() > 40L);
        this.movingCells.put(pos, new MovingCellEntry(cell, time));
    }

    @Nullable
    public AssembledCell takeMovingCell(long pos, long time) {
        MovingCellEntry entry = this.movingCells.remove(pos);
        return entry == null || time - entry.time() > 40L ? null : entry.cell();
    }

    public record MovingCellEntry(AssembledCell cell, long time) {
    }
}
