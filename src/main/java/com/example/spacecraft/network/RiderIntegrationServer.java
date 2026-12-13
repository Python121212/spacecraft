package com.example.spacecraft.network;

import com.example.spacecraft.Spacecraft;
import com.example.spacecraft.entity.PhysicsBoxEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Integrated-client diagnostic only: deterministic floor, real player, then a physical impulse. */
@Mod.EventBusSubscriber(modid = Spacecraft.MOD_ID)
public final class RiderIntegrationServer {
    private static int ticks;
    private static PhysicsBoxEntity body;
    private static double maxRotation;
    private static BlockPos base;
    private static int supportAtImpulse;
    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (!RiderDiagnostics.ENABLED || event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        if (server.getPlayerList().getPlayers().isEmpty()) return;
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        ServerLevel level = player.serverLevel();
        ticks++;
        if (ticks == 5) {
            base = new BlockPos(player.blockPosition().getX(), 110, player.blockPosition().getZ());
            for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
                level.setBlock(base.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 0; y < 7; y++) level.setBlock(base.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
            }
            body = Spacecraft.PHYSICS_BOX.get().create(level);
            if (body == null) throw new IllegalStateException("Could not create test body");
            body.setPos(base.getX() + 0.5, 110, base.getZ() + 0.5);
            level.addFreshEntity(body);
            player.connection.teleport(body.getX(), 112.5, body.getZ(), 0, 0);
        }
        if (ticks == 75) {
            RiderDiagnostics.reset();
            try { body.integrationTestImpulse(); }
            catch (Exception ex) { throw new RuntimeException(ex); }
            supportAtImpulse = body.riderSupportIndex(player.getBoundingBox(), 0.12);
            System.out.println("SPACECRAFT_INTEGRATION_IMPULSE player=" + player.position() + " body=" + body.position());
        }
        if (ticks >= 75 && body != null) maxRotation = Math.max(maxRotation,
            Math.sqrt(body.qx() * body.qx() + body.qy() * body.qy() + body.qz() * body.qz()));
        if (ticks == 135) {
            System.out.println("SPACECRAFT_INTEGRATION_RESULT kind=box support=" + supportAtImpulse + " rotation=" + maxRotation + " sent=" + RiderDiagnostics.SENT.get()
                + " rejected=" + RiderDiagnostics.REJECTED.get() + " corrected=" + RiderDiagnostics.CORRECTED.get()
                + " airborne=" + RiderDiagnostics.UNGROUNDED.get() + " no_support=" + RiderDiagnostics.NO_SUPPORT.get()
                + " client_teleports=" + RiderDiagnostics.CLIENT_TELEPORT.get() + " player=" + player.position() + " body=" + body.position());
        }
        // Second phase uses the actual assembled stone + assembler geometry, not a debug cube.
        if (ticks == 145) {
            body.discard();
            body = Spacecraft.PHYSICS_BOX.get().create(level);
            if (body == null) throw new IllegalStateException("Could not create assembled test body");
            body.setPos(base.getX() + 0.5, 110, base.getZ() + 0.5);
            body.configureAssembly(Direction.EAST, base, base.east(), Blocks.STONE.defaultBlockState());
            body.clearIgnoredSources();
            level.addFreshEntity(body);
            player.connection.teleport(body.getX(), 112.5, body.getZ(), 0, 0);
            maxRotation = 0;
        }
        if (ticks == 215) {
            RiderDiagnostics.reset();
            supportAtImpulse = body.riderSupportIndex(player.getBoundingBox(), 0.12);
            try { body.integrationTestImpulse(); }
            catch (Exception ex) { throw new RuntimeException(ex); }
            System.out.println("SPACECRAFT_INTEGRATION_ASSEMBLED_IMPULSE player=" + player.position() + " body=" + body.position());
        }
        if (ticks >= 215 && body != null) maxRotation = Math.max(maxRotation,
            Math.sqrt(body.qx() * body.qx() + body.qy() * body.qy() + body.qz() * body.qz()));
        if (ticks == 275) {
            System.out.println("SPACECRAFT_INTEGRATION_ASSEMBLED_RESULT kind=assembled support=" + supportAtImpulse
                + " rotation=" + maxRotation + " sent=" + RiderDiagnostics.SENT.get()
                + " rejected=" + RiderDiagnostics.REJECTED.get() + " corrected=" + RiderDiagnostics.CORRECTED.get()
                + " airborne=" + RiderDiagnostics.UNGROUNDED.get() + " no_support=" + RiderDiagnostics.NO_SUPPORT.get()
                + " client_teleports=" + RiderDiagnostics.CLIENT_TELEPORT.get() + " player=" + player.position() + " body=" + body.position());
        }
    }
}
