//? if >=26.4 {
/*package dev.tazer.offgrid.mixin.compat.sodium;

import dev.tazer.offgrid.compat.sodium.ChunkVertexConsumerAccess;
import dev.tazer.offgrid.platform.condition.IfModPresent;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.buffers.ChunkVertexConsumer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@IfModPresent("sodium")
@Mixin(value = ChunkVertexConsumer.class, remap = false)
public class ChunkVertexConsumerMixin implements ChunkVertexConsumerAccess {
	@Shadow
	@Final
	private ChunkBuildBuffers buffers;

	@Shadow
	private Material material;

	@Override
	public ChunkModelBuilder offgrid$getModelBuilder() {
		return buffers.get(material);
	}
}
*///?}
