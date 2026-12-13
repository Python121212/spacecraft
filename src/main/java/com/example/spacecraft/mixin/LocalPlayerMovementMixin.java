package com.example.spacecraft.mixin;

import com.example.spacecraft.client.RiderMovementSender;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Preserve vanilla sprint/sneak and packet bookkeeping; only swap the movement packet. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMovementMixin {
    @Redirect(method = "sendPosition", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private void spacecraft$sendMovement(ClientPacketListener connection, Packet<?> packet) {
        if (packet instanceof ServerboundMovePlayerPacket && RiderMovementSender.sendRelative((LocalPlayer) (Object) this)) return;
        connection.send(packet);
    }
}
