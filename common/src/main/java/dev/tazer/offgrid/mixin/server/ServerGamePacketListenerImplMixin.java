package dev.tazer.offgrid.mixin.server;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.tazer.offgrid.world.Interactions;
import dev.tazer.offgrid.world.OffgridLevel;
import dev.tazer.offgrid.world.Offsets;
import dev.tazer.offgrid.world.OverlayFocus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.FilteredText;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
//? if >=26.3 {
/*import net.minecraft.world.level.block.entity.SignTextSlot;
*///?}

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {

    @Shadow
    public ServerPlayer player;

    @Inject(method = "updateSignText", at = @At("HEAD"), cancellable = true)
    private void offgrid$updateOverlaySign(ServerboundSignUpdatePacket packet, List<FilteredText> lines, CallbackInfo ci) {
        //? if >=26.3 {
        /*boolean handled = Interactions.updateSign(this.player, packet.pos(), packet.slot() == SignTextSlot.FRONT, lines);
        *///?} else {
        boolean handled = Interactions.updateSign(this.player, packet.getPos(), packet.isFrontText(), lines);
        //?}
        if (handled) {
            ci.cancel();
        }
    }

    @Inject(method = "handleUseItemOn", at = @At("HEAD"))
    private void offgrid$dropOverlayFocus(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        if (this.player.serverLevel().getServer().isSameThread()) {
            OverlayFocus.clear(this.player.serverLevel(), this.player);
        }
    }

    @ModifyExpressionValue(method = "handleUseItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;atCenterOf(Lnet/minecraft/core/Vec3i;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 offgrid$centreMovedBlock(Vec3 centre, @Local BlockPos pos) {
        Vec3 offset = Offsets.at(this.player.serverLevel(), pos);
        return offset == null ? centre : centre.add(offset);
    }

    @Inject(method = "handleUseItemOn", at = @At("RETURN"))
    private void offgrid$resyncUsedCells(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        //? if >=26.3 {
        /*BlockHitResult hit = packet.hitResult();
        *///?} else {
        BlockHitResult hit = packet.getHitResult();
        //?}
        BlockPos pos = hit.getBlockPos();
        OffgridLevel.of(this.player.serverLevel()).sendCell(this.player, pos);
        OffgridLevel.of(this.player.serverLevel()).sendCell(this.player, pos.relative(hit.getDirection()));
    }
}
