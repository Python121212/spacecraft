package com.example.spacecraft.network;

import com.example.spacecraft.Spacecraft;
import com.example.spacecraft.block.PhysicsAssemblerBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

public final class AssemblerNetwork {
    private static final String PROTOCOL = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(Spacecraft.MOD_ID, "main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private AssemblerNetwork() { }

    public static void register() {
        CHANNEL.registerMessage(0, SetLever.class, SetLever::encode, SetLever::decode, SetLever::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    public static void sendLever(BlockPos pos, boolean up) { CHANNEL.sendToServer(new SetLever(pos, up)); }

    private record SetLever(BlockPos pos, boolean up) {
        void encode(FriendlyByteBuf buffer) { buffer.writeBlockPos(pos); buffer.writeBoolean(up); }
        static SetLever decode(FriendlyByteBuf buffer) { return new SetLever(buffer.readBlockPos(), buffer.readBoolean()); }

        static void handle(SetLever message, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> {
                ServerPlayer player = context.getSender();
                if (player == null || !player.isAlive() || player.isSpectator()) return;
                var level = player.serverLevel();
                BlockPos pos = message.pos;
                if (!level.hasChunkAt(pos) || player.distanceToSqr(Vec3.atCenterOf(pos)) > 64.0 || !level.mayInteract(player, pos)) return;
                BlockState state = level.getBlockState(pos);
                if (!state.is(Spacecraft.PHYSICS_ASSEMBLER.get())) return;
                if (state.getValue(PhysicsAssemblerBlock.LEVER_UP) == message.up) return;
                level.setBlock(pos, state.setValue(PhysicsAssemblerBlock.LEVER_UP, message.up), 3);
                level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, message.up ? 0.6F : 0.5F);
            });
            context.setPacketHandled(true);
        }
    }
}
