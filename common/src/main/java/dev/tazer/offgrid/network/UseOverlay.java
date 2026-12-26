package dev.tazer.offgrid.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;

public record UseOverlay(int id, InteractionHand hand, BlockHitResult hit, int sequence) {

    public static UseOverlay read(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        //? if >=26.3 {
        /*InteractionHand hand = InteractionHand.STREAM_CODEC.decode(buf);
        BlockHitResult hit = BlockHitResult.STREAM_CODEC.decode(buf);
        *///?} else {
        InteractionHand hand = buf.readEnum(InteractionHand.class);
        BlockHitResult hit = buf.readBlockHitResult();
        //?}
        return new UseOverlay(id, hand, hit, buf.readVarInt());
    }

    public static void write(FriendlyByteBuf buf, UseOverlay packet) {
        buf.writeVarInt(packet.id);
        //? if >=26.3 {
        /*InteractionHand.STREAM_CODEC.encode(buf, packet.hand);
        BlockHitResult.STREAM_CODEC.encode(buf, packet.hit);
        *///?} else {
        buf.writeEnum(packet.hand);
        buf.writeBlockHitResult(packet.hit);
        //?}
        buf.writeVarInt(packet.sequence);
    }
}
