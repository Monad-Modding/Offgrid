package dev.tazer.offgrid.world;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class Transaction {

    @Nullable
    private final Transaction previous;
    private final Level level;
    private final BlockPos pos;
    private final List<Runnable> deferred = new ArrayList<>();

    private boolean refused;

    private Transaction(@Nullable Transaction previous, Level level, BlockPos pos) {
        this.previous = previous;
        this.level = level;
        this.pos = pos;
    }

    public static InteractionResult run(Player player, Level level, BlockPos pos, Supplier<InteractionResult> action) {
        Inventory inventory = player.getInventory();
        ItemStack[] before = new ItemStack[inventory.getContainerSize()];
        for (int slot = 0; slot < before.length; slot++) {
            before[slot] = inventory.getItem(slot).copy();
        }

        CompoundTag contents = OffgridLevel.of(level).getCell(pos) == null ? null : BlockEntities.saveAt(level, pos);
        Transaction transaction = new Transaction(Scope.get(Scope.TRANSACTION), level, pos);
        InteractionResult result = Scope.with(Scope.TRANSACTION, transaction, action);

        if (transaction.refused) {
            for (int slot = 0; slot < before.length; slot++) {
                if (!ItemStack.matches(inventory.getItem(slot), before[slot])) {
                    inventory.setItem(slot, before[slot]);
                }
            }

            BlockEntity blockEntity = contents == null ? null : level.getBlockEntity(pos);
            if (blockEntity != null && !contents.equals(BlockEntities.save(blockEntity, level.registryAccess()))) {
                BlockEntities.load(blockEntity, contents, level.registryAccess());
                blockEntity.setChanged();
            }

            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.containerMenu.sendAllDataToRemote();
            }

            return InteractionResult.FAIL;
        }

        for (Runnable effect : transaction.deferred) {
            if (transaction.previous != null) {
                transaction.previous.deferred.add(effect);
            } else {
                effect.run();
            }
        }

        return result;
    }

    public static boolean isOpen() {
        return Scope.get(Scope.TRANSACTION) != null;
    }

    public static boolean isUsing(Level level, BlockPos pos) {
        Transaction transaction = Scope.get(Scope.TRANSACTION);
        return transaction != null && transaction.level == level && transaction.pos.equals(pos);
    }

    public static boolean defer(Runnable effect) {
        if (Swing.hold(effect)) return true;
        Transaction transaction = Scope.get(Scope.TRANSACTION);
        if (transaction == null) return false;
        transaction.deferred.add(effect);

        return true;
    }

    public static void refuse() {
        Transaction transaction = Scope.get(Scope.TRANSACTION);
        if (transaction != null) {
            transaction.refused = true;
        }
    }
}
