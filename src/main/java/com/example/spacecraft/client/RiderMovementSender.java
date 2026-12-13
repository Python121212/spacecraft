package com.example.spacecraft.client;

import com.example.spacecraft.entity.PhysicsBoxEntity;
import com.example.spacecraft.network.AssemblerNetwork;
import net.minecraft.client.player.LocalPlayer;

/** Only substitutes movement packets while the local player is supported by a physics body. */
public final class RiderMovementSender {
    private RiderMovementSender() { }
    public static boolean sendRelative(LocalPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isPassenger() || !player.onGround()) return false;
        var candidates = player.level().getEntitiesOfClass(PhysicsBoxEntity.class, player.getBoundingBox().inflate(2.5));
        PhysicsBoxEntity chosen = null;
        double best = Double.POSITIVE_INFINITY;
        for (var box : candidates) {
            if (!box.supportsRider(player.getBoundingBox(), 0.08)) continue;
            double distance = player.distanceToSqr(box);
            if (distance < best) { chosen = box; best = distance; }
        }
        if (chosen == null) return false;
        var local = chosen.toLocalPosition(player.position());
        AssemblerNetwork.sendRiderMovement(chosen.getId(), chosen.getUUID(), local, player.getYRot(), player.getXRot());
        return true;
    }
}
