//? if <26 {
package dev.tazer.offgrid.compat.create;

import com.simibubi.create.api.schematic.nbt.SafeNbtWriterRegistry;
import com.simibubi.create.api.schematic.requirement.SchematicRequirementRegistries;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import dev.tazer.offgrid.registry.OffgridBlocks;
import dev.tazer.offgrid.slab.MixedSlabBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class MixedSlabPrinting {

    public static void register() {
        SchematicRequirementRegistries.BLOCKS.register(OffgridBlocks.getMixedSlab(), MixedSlabPrinting::requirement);
        //? if >=1.21 {
        SafeNbtWriterRegistry.REGISTRY.register(OffgridBlocks.getMixedSlabEntity(), (entity, tag, registries) -> writeSafe(entity, tag));
        //?} else {
        /*SafeNbtWriterRegistry.REGISTRY.register(OffgridBlocks.getMixedSlabEntity(), MixedSlabPrinting::writeSafe);
        *///?}
    }

    private static ItemRequirement requirement(BlockState state, @Nullable BlockEntity entity) {
        if (!(entity instanceof MixedSlabBlockEntity slab) || !slab.isComplete()) return ItemRequirement.INVALID;
        return ItemRequirement.of(slab.getFirst(), null).union(ItemRequirement.of(slab.getSecond(), null));
    }

    private static void writeSafe(BlockEntity entity, CompoundTag tag) {
        if (entity instanceof MixedSlabBlockEntity slab) {
            slab.writeHalves(tag);
        }
    }
}
//?}
