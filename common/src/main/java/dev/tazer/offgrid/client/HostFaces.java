package dev.tazer.offgrid.client;

import dev.tazer.offgrid.world.Offsets;
import dev.tazer.offgrid.world.Overlays;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
//? if >=26 {
/*import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
*///?} else {
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
//?}

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class HostFaces extends AbstractList<AABB> {

    private static final Direction[] SIDES = {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private static final Map<BlockState, Cached> CACHE = new ConcurrentHashMap<>();

    private final List<Face> faces;
    private final List<AABB> bounds;

    private HostFaces(List<Face> faces) {
        this.faces = List.copyOf(faces);
        List<AABB> bounds = new ArrayList<>(faces.size());

        for (Face face : faces) {
            bounds.add(face.bounds());
        }

        this.bounds = List.copyOf(bounds);
    }

    public static List<AABB> of(BlockGetter getter, BlockState host, BlockPos pos, Vec3 offset, List<AABB> fallback) {
        if (host.getRenderShape() != RenderShape.MODEL) return fallback;
        //? if >=26 {
        /*BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(host);
        *///?} else {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(host);
        //?}
        Cached cached = CACHE.get(host);
        if (cached == null || cached.model() != model) {
            cached = new Cached(model, compute(host, pos, model));
            CACHE.put(host, cached);
        }

        return cached.faces() == null ? fallback : cached.faces().moved(Offsets.ofModel(getter, pos, host).subtract(offset));
    }

    //? if >=26 {
    /*@Nullable
    private static HostFaces compute(BlockState host, BlockPos pos, BlockStateModel model) {
        List<Face> faces = new ArrayList<>();
        List<BlockStateModelPart> parts = new ArrayList<>();
        boolean drawn = false;
        model.collectParts(RandomSource.create(host.getSeed(pos)), parts);

        for (BlockStateModelPart part : parts) {
            for (Direction side : SIDES) {
                drawn |= add(faces, part.getQuads(side));
            }
        }

        return drawn ? new HostFaces(faces) : null;
    }
    *///?} else {
    @Nullable
    private static HostFaces compute(BlockState host, BlockPos pos, BakedModel model) {
        List<Face> faces = new ArrayList<>();
        RandomSource random = RandomSource.create();
        boolean drawn = false;
        long seed = host.getSeed(pos);

        for (Direction side : SIDES) {
            random.setSeed(seed);
            drawn |= add(faces, model.getQuads(host, side, random));
        }

        return drawn ? new HostFaces(faces) : null;
    }
    //?}

    private static boolean add(List<Face> faces, List<BakedQuad> quads) {
        for (BakedQuad quad : quads) {
            Face face = QuadClipper.face(quad);
            if (face != null) {
                faces.add(face);
            }
        }

        return !quads.isEmpty();
    }

    private HostFaces moved(Vec3 offset) {
        if (this.faces.isEmpty() || Overlays.isZero(offset)) return this;
        List<Face> moved = new ArrayList<>(this.faces.size());

        for (Face face : this.faces) {
            moved.add(face.moved(offset));
        }

        return new HostFaces(moved);
    }

    public List<Face> getFaces() {
        return this.faces;
    }

    @Override
    public AABB get(int index) {
        return this.bounds.get(index);
    }

    @Override
    public int size() {
        return this.bounds.size();
    }

    public record Cached(Object model, @Nullable HostFaces faces) {
    }

    public record Face(int axis, float plane, float[] points, float winding) {

        private Face moved(Vec3 offset) {
            float[] shift = {(float) offset.x, (float) offset.y, (float) offset.z};
            float[] points = this.points.clone();

            for (int i = 0; i < points.length; i++) {
                points[i] += shift[i % 3];
            }

            return new Face(this.axis, this.plane + shift[this.axis], points, this.winding);
        }

        public AABB bounds() {
            double[] min = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
            double[] max = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};

            for (int vertex = 0; vertex < 4; vertex++) {
                for (int component = 0; component < 3; component++) {
                    min[component] = Math.min(min[component], this.points[vertex * 3 + component]);
                    max[component] = Math.max(max[component], this.points[vertex * 3 + component]);
                }
            }

            return new AABB(min[0], min[1], min[2], max[0], max[1], max[2]);
        }
    }
}
