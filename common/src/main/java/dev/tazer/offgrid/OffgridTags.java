package dev.tazer.offgrid;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;

public class OffgridTags {

    public static final TagKey<Block> CAN_OFFSET = TagKey.create(Registries.BLOCK, Offgrid.id("can_offset"));
    public static final TagKey<Block> CAN_OVERLAY = TagKey.create(Registries.BLOCK, Offgrid.id("can_overlay"));
    public static final TagKey<Block> FACING_ATTACHING = TagKey.create(Registries.BLOCK, Offgrid.id("facing_attaching"));
    public static final TagKey<Block> HANGS_FROM_CEILING = TagKey.create(Registries.BLOCK, Offgrid.id("hangs_from_ceiling"));
    public static final TagKey<Block> CAN_BLOCKLOG = TagKey.create(Registries.BLOCK, Offgrid.id("can_blocklog"));
    public static final TagKey<Block> BLOCKLOGGABLE = TagKey.create(Registries.BLOCK, Offgrid.id("blockloggable"));
    public static final TagKey<Block> NO_OVERLAYS = TagKey.create(Registries.BLOCK, Offgrid.id("no_overlays"));
    public static final TagKey<Block> NEVER_OFFGRID = TagKey.create(Registries.BLOCK, Offgrid.id("never_offgrid"));
    public static final TagKey<Block> LAYERS = TagKey.create(Registries.BLOCK, Offgrid.id("layers"));
    public static final TagKey<EntityType<?>> NEVER_OFFGRID_ENTITIES = TagKey.create(Registries.ENTITY_TYPE, Offgrid.id("never_offgrid"));
    public static final TagKey<EntityType<?>> SURFACE_ATTACHING = TagKey.create(Registries.ENTITY_TYPE, Offgrid.id("surface_attaching"));
}
