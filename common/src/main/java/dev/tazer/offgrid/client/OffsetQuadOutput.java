//? if >=26.4 {
/*package dev.tazer.offgrid.client;

import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.function.BinaryOperator;

public record OffsetQuadOutput(BlockQuadOutput output, Vec3 offset) implements BlockQuadOutput {

    private static BinaryOperator<BakedQuad> extras = (moved, quad) -> moved;

    public static void setExtras(BinaryOperator<BakedQuad> copier) {
        extras = copier;
    }

    @Override
    public void put(float x, float y, float z, BakedQuad quad, QuadInstance instance) {
        BakedQuad moved = new BakedQuad(this.move(quad.position0()), this.move(quad.position1()), this.move(quad.position2()), this.move(quad.position3()), quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(), quad.direction(), quad.materialInfo());
        this.output.put(x, y, z, extras.apply(moved, quad), instance);
    }

    private Vector3fc move(Vector3fc position) {
        return position.add((float) this.offset.x, (float) this.offset.y, (float) this.offset.z, new Vector3f());
    }
}
*///?}
