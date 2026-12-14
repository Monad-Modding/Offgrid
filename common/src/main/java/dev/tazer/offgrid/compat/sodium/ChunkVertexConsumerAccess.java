//? if >1.21 {
package dev.tazer.offgrid.compat.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuilder;

public interface ChunkVertexConsumerAccess {

	default ChunkModelBuilder offgrid$getModelBuilder() {
		throw new AssertionError("Unimplemented mixin!");
	}
}
//?}