package dev.tazer.offgrid.world;

import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Dynamic;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.function.UnaryOperator;

public class SavedCells {

    private final DataFixer fixer;
    private final int from;
    private final int to;

    public SavedCells(DataFixer fixer, int from, int to) {
        this.fixer = fixer;
        this.from = from;
        this.to = to;
    }

    public CompoundTag update(DataFixTypes type, CompoundTag tag) {
        Dynamic<?> data = new Dynamic<>(NbtOps.INSTANCE, tag);

        if (type == DataFixTypes.CHUNK) {
            for (String attachments : List.of("neoforge:attachments", "fabric:attachments")) {
                data = this.updateAt(data, List.of(attachments, "offgrid:chunk"), chunk -> this.updateEach(chunk, "cells", this::updateCell));
            }

            data = this.updateEach(data, "block_entities", this::updateBlockEntity);
        } else if (type == DataFixTypes.STRUCTURE) {
            data = this.updateEach(data, "offgrid:cells", this::updateCell);
            data = this.updateEach(data, "blocks", block -> this.updateAt(block, List.of("nbt"), this::updateBlockEntity));
        }

        return (CompoundTag) data.getValue();
    }

    private Dynamic<?> updateCell(Dynamic<?> cell) {
        return this.updateEach(cell, "overlays", overlay -> this.updateBlock(overlay, "state", "block_entity"));
    }

    private Dynamic<?> updateBlockEntity(Dynamic<?> blockEntity) {
        Dynamic<?> updated = this.updateAt(blockEntity, List.of("offgrid:moving_block"), this::updateMovingBlock);
        if (!blockEntity.get("id").asString("").equals("offgrid:mixed_slab")) return updated;
        return this.updateBlock(this.updateBlock(updated, "first", "first_block_entity"), "second", "second_block_entity");
    }

    private Dynamic<?> updateMovingBlock(Dynamic<?> moving) {
        Dynamic<?> first = this.updateState(moving, "first");
        Dynamic<?> second = this.updateState(first, "second");
        return this.updateAt(second, List.of("cell"), this::updateCell);
    }

    private Dynamic<?> updateState(Dynamic<?> holder, String key) {
        return this.updateAt(holder, List.of(key), state -> this.fix(References.BLOCK_STATE, state));
    }

    private Dynamic<?> updateBlock(Dynamic<?> holder, String stateKey, String entityKey) {
        Dynamic<?> updated = this.updateState(holder, stateKey);
        BlockState state = updated.get(stateKey).result().flatMap(saved -> BlockState.CODEC.parse(saved).result()).orElse(null);
        if (state == null || !state.hasBlockEntity()) return updated;

        for (BlockEntityType<?> type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
            if (type.isValid(state)) {
                String id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type).toString();
                return this.updateAt(updated, List.of(entityKey), entity -> this.fix(References.BLOCK_ENTITY, entity.set("id", entity.createString(id))).remove("id"));
            }
        }

        return updated;
    }

    private <T> Dynamic<T> fix(DSL.TypeReference type, Dynamic<T> data) {
        return this.fixer.update(type, data, this.from, this.to);
    }

    private Dynamic<?> updateEach(Dynamic<?> data, String key, UnaryOperator<Dynamic<?>> change) {
        return this.updateAt(data, List.of(key), list -> list.createList(list.asStream().map(change)));
    }

    private Dynamic<?> updateAt(Dynamic<?> data, List<String> path, UnaryOperator<Dynamic<?>> change) {
        if (path.isEmpty()) return change.apply(data);
        return data.update(path.get(0), child -> this.updateAt(child, path.subList(1, path.size()), change));
    }
}
