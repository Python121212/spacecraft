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
        int support = -1;
        double best = Double.POSITIVE_INFINITY;
        for (var box : candidates) {
            int index = box.riderSupportIndex(player.getBoundingBox(), 0.08);
            if (index < 0) continue;
            double distance = player.distanceToSqr(box);
            if (distance < best) { chosen = box; support = index; best = distance; }
        }
        if (chosen == null) return false;
        var local = chosen.toLocalPosition(player.position());
        double offset = player.getBoundingBox().minY - chosen.riderSupportHeight(support);
        AssemblerNetwork.sendRiderMovement(chosen.getId(), chosen.getUUID(), local, support, offset, player.getYRot(), player.getXRot());
        return true;
    }
}
