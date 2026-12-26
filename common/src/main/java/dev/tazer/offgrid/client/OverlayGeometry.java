package dev.tazer.offgrid.client;

import dev.tazer.offgrid.world.BlockEntities;
import dev.tazer.offgrid.world.Blocklogging;
import dev.tazer.offgrid.world.Cell;
import dev.tazer.offgrid.world.Layers;
import dev.tazer.offgrid.world.OffgridChunk;
import dev.tazer.offgrid.world.OffgridLevel;
import dev.tazer.offgrid.world.Offsets;
import dev.tazer.offgrid.world.Overlay;
import dev.tazer.offgrid.world.Overlays;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
//? if >=26.4 {
/*import com.mojang.blaze3d.vertex.SectionBufferBuilder;
*///?} else {
import com.mojang.blaze3d.vertex.VertexConsumer;
//?}
//? if >=26 {
/*import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;

import java.util.function.Function;
*///?} else {
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;

import java.util.function.Function;
//?}

public class OverlayGeometry {

    public static boolean hasOverlays(BlockGetter getter, BlockPos origin) {
        return scan(getter, origin, null);
    }

    public static List<Entry> collect(BlockGetter getter, BlockPos origin) {
        List<Entry> entries = new ArrayList<>();
        scan(getter, origin, entries);
        return entries;
    }

    private static boolean scan(BlockGetter getter, BlockPos origin, @Nullable List<Entry> into) {
        OffgridLevel offgrid = OffgridLevel.find(getter);
        if (offgrid == null || offgrid.isEmpty()) return false;
        OffgridChunk chunk = offgrid.getChunk(ChunkPos.asLong(origin.getX() >> 4, origin.getZ() >> 4));
        if (chunk == null) return false;
        boolean found = false;
        int minY = origin.getY();
        int maxY = minY + 15;

        for (Long2ObjectMap.Entry<Cell> entry : chunk.getCells().long2ObjectEntrySet()) {
            Cell cell = entry.getValue();
            if (!cell.hasOverlays()) {
                continue;
            }

            int y = BlockPos.getY(entry.getLongKey());
            if (y < minY || y > maxY) {
                continue;
            }

            for (Overlay overlay : cell.overlays()) {
                BlockState state = overlay.getState();
                if (state.getRenderShape() != RenderShape.MODEL) {
                    continue;
                }

                if (into == null) return true;
                BlockPos host = BlockPos.of(entry.getLongKey());
                Blocklogging.Blocklog cut = Blocklogging.at(getter, host, overlay);
                List<AABB> open = cut == null ? null : cut.open();
                if (open instanceof Layers.HostOutline) {
                    open = HostFaces.of(getter, Blocklogging.hostState(getter, host), host, overlay.getOffset(), open);
                }

                into.add(new Entry(host, overlay, state, overlay.getOffset(), open));
                found = true;
            }
        }

        return found;
    }

    //? if >=26.4 {
    /*public static void render(BlockAndTintGetter region, BlockPos origin, Function<ChunkSectionLayer, SectionBufferBuilder> buffers) {
        render(region, origin, collect(region, origin), buffers);
    }

    public static void render(BlockAndTintGetter region, BlockPos origin, List<Entry> entries, Function<ChunkSectionLayer, SectionBufferBuilder> buffers) {
        OverlayShaderTags tags = OverlayShaderTags.create();
        render(region, origin, entries, (x, y, z, quad, instance) -> tags.tag(buffers.apply(quad.materialInfo().layer())).addQuad(x, y, z, quad, instance), tags);
    }
    *///?} else if >=26 {
    /*public static void render(BlockAndTintGetter region, BlockPos origin, Function<ChunkSectionLayer, VertexConsumer> buffers) {
        render(region, origin, collect(region, origin), buffers);
    }

    public static void render(BlockAndTintGetter region, BlockPos origin, List<Entry> entries, Function<ChunkSectionLayer, VertexConsumer> buffers) {
        OverlayShaderTags tags = OverlayShaderTags.create();
        render(region, origin, entries, (x, y, z, quad, instance) -> tags.tag(buffers.apply(quad.materialInfo().layer())).putBlockBakedQuad(x, y, z, quad, instance), tags);
    }
    *///?}

    //? if >=26 {
    /*private static void render(BlockAndTintGetter region, BlockPos origin, List<Entry> entries, BlockQuadOutput output, OverlayShaderTags tags) {
        if (entries.isEmpty()) return;
        Minecraft minecraft = Minecraft.getInstance();
        ModelBlockRenderer loose = new ModelBlockRenderer(minecraft.options.ambientOcclusion().get(), false, minecraft.getBlockColors());
        ModelBlockRenderer culled = new ModelBlockRenderer(minecraft.options.ambientOcclusion().get(), true, minecraft.getBlockColors());
        BlockStateModelSet models = minecraft.getModelManager().getBlockStateModelSet();
        Offsets.suppress(() -> {
            for (Entry entry : entries) {
                BlockPos host = entry.host();
                BlockState state = entry.state();
                ModelBlockRenderer renderer = entry.culls() ? culled : loose;
                BlockStateModel model = entry.model(models.get(state));
                tags.enter(entry);
                //? if >=26.4 {
                /^BlockPos cell = host.subtract(origin);
                BlockQuadOutput target = entry.culls() ? output : new OffsetQuadOutput(output, entry.offset());
                entry.view(() -> renderer.tesselateBlock(target, cell.getX(), cell.getY(), cell.getZ(), region, host, state, model, state.getSeed(host)));
                ^///?} else {
                entry.view(() -> renderer.tesselateBlock(output, entry.x(origin), entry.y(origin), entry.z(origin), region, host, state, model, state.getSeed(host)));
                //?}
                tags.exit();
            }
        });
    }
    *///?} else {
    public static void render(BlockAndTintGetter region, BlockPos origin, Function<RenderType, VertexConsumer> buffers) {
        List<Entry> entries = collect(region, origin);
        if (entries.isEmpty()) return;
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        PoseStack poseStack = new PoseStack();
        RandomSource random = RandomSource.create();
        OverlayShaderTags tags = OverlayShaderTags.create();
        Offsets.suppress(() -> {
            for (Entry entry : entries) {
                poseStack.pushPose();
                poseStack.translate(entry.x(origin), entry.y(origin), entry.z(origin));
                tags.enter(entry);
                VertexConsumer buffer = tags.tag(buffers.apply(ItemBlockRenderTypes.getChunkRenderType(entry.state())));
                entry.view(() -> {
                    if (entry.open() == null) {
                        dispatcher.renderBatched(entry.state(), entry.host(), region, poseStack, buffer, entry.culls(), random);
                    } else {
                        dispatcher.getModelRenderer().tesselateBlock(region, entry.model(dispatcher.getBlockModel(entry.state())), entry.state(), entry.host(), poseStack, buffer, entry.culls(), random, entry.state().getSeed(entry.host()), OverlayTexture.NO_OVERLAY);
                    }
                });
                tags.exit();
                poseStack.popPose();
            }
        });
    }
    //?}

    public record Entry(BlockPos host, Overlay overlay, BlockState state, Vec3 offset, @Nullable List<AABB> open) {

        public boolean culls() {
            return Overlays.isZero(this.offset);
        }

        public void view(Runnable action) {
            BlockEntities.viewing(this.overlay.getBlockEntity(), action);
        }

        //? if >=26 {
        /*public BlockStateModel model(BlockStateModel model) {
            return this.open == null ? model : BlockloggedStateModel.wrap(model, this.open);
        }
        *///?} else {
        public BakedModel model(BakedModel model) {
            return this.open == null ? model : new BlockloggedBakedModel(model, this.open);
        }
        //?}

        public float x(BlockPos origin) {
            return (float) (this.host.getX() - origin.getX() + this.offset.x);
        }

        public float y(BlockPos origin) {
            return (float) (this.host.getY() - origin.getY() + this.offset.y);
        }

        public float z(BlockPos origin) {
            return (float) (this.host.getZ() - origin.getZ() + this.offset.z);
        }
    }
}
