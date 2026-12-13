package com.example.spacecraft.mixin;

import com.example.spacecraft.network.RiderDiagnostics;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPositionDiagnosticsMixin {
    @Inject(method = "handleMovePlayer", at = @At("HEAD"))
    private void spacecraft$countCorrection(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        // PacketUtils re-dispatches the same handler from the network to the client thread.
        // Count it once, on the client thread after the handoff.
        if (RiderDiagnostics.ENABLED && Minecraft.getInstance().isSameThread()) RiderDiagnostics.CLIENT_TELEPORT.incrementAndGet();
    }
}
