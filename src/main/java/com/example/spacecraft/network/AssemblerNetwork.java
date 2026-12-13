package com.example.spacecraft.network;

import com.example.spacecraft.Spacecraft;
import com.example.spacecraft.block.PhysicsAssemblerBlock;
import com.example.spacecraft.entity.PhysicsBoxEntity;
import com.mojang.logging.LogUtils;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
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
import java.util.UUID;
import java.util.function.Supplier;

public final class AssemblerNetwork {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PROTOCOL = "3";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(Spacecraft.MOD_ID, "main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private AssemblerNetwork() { }

    public static void register() {
        CHANNEL.registerMessage(0, SetLever.class, SetLever::encode, SetLever::decode, SetLever::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, SetEntityLever.class, SetEntityLever::encode, SetEntityLever::decode, SetEntityLever::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    public static void sendEntityLever(int id, UUID uuid, boolean up) { CHANNEL.sendToServer(new SetEntityLever(id, uuid, up)); }

    private record SetEntityLever(int id, UUID uuid, boolean up) {
        void encode(FriendlyByteBuf buffer) { buffer.writeVarInt(id); buffer.writeUUID(uuid); buffer.writeBoolean(up); }
        static SetEntityLever decode(FriendlyByteBuf buffer) { return new SetEntityLever(buffer.readVarInt(), buffer.readUUID(), buffer.readBoolean()); }
        static void handle(SetEntityLever message, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> {
                ServerPlayer player = context.getSender();
                if (player == null || !player.isAlive() || player.isSpectator() || message.up) return;
                var entity = player.serverLevel().getEntity(message.id);
                if (!(entity instanceof PhysicsBoxEntity box) || !box.isAlive() || !box.isAssembled()
                    || !box.getUUID().equals(message.uuid) || player.distanceToSqr(box) > 64.0) return;
                if (box.tryRecover(player)) {
                    player.serverLevel().playSound(null, box.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, 0.5F);
                }
            });
            context.setPacketHandled(true);
        }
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
                if (message.up) {
                    assemble(player, pos, state);
                } else {
                    level.setBlock(pos, state.setValue(PhysicsAssemblerBlock.LEVER_UP, false), 3);
                    level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, 0.5F);
                }
            });
            context.setPacketHandled(true);
        }
    }
    private static void assemble(ServerPlayer player, BlockPos pos, BlockState assemblerState) {
        var level = player.serverLevel();
        Direction facing = assemblerState.getValue(PhysicsAssemblerBlock.FACING);
        BlockPos target = pos.relative(facing.getOpposite());
        if (!level.hasChunkAt(target) || !level.mayInteract(player, target)
                || !level.getBlockState(target).equals(Blocks.STONE.defaultBlockState())
                || level.getBlockEntity(target) != null
                || !level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(target), e -> e.isAlive() && !e.isSpectator()).isEmpty()
                || !level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(pos), e -> e.isAlive() && !e.isSpectator()).isEmpty()) {
            player.displayClientMessage(Component.translatable("message.spacecraft.assembly_unsupported"), true);
            return;
        }
        PhysicsBoxEntity box = null;
        boolean removedAssembler = false, removedStone = false, added = false;
        try {
            box = Spacecraft.PHYSICS_BOX.get().create(level);
            if (box == null) throw new IllegalStateException("Could not create assembly");
            box.moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0, 0);
            box.configureAssembly(facing, target, pos);
            // Allocate physics first; failure leaves both original blocks untouched.
            box.initializePhysics();
            if (!level.getBlockState(pos).equals(assemblerState) || !level.getBlockState(target).is(Blocks.STONE))
                throw new IllegalStateException("Source blocks changed");
            removedAssembler = level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            if (!removedAssembler) throw new IllegalStateException("Could not remove assembler");
            removedStone = level.setBlock(target, Blocks.AIR.defaultBlockState(), 3);
            if (!removedStone) throw new IllegalStateException("Could not remove stone");
            box.clearIgnoredSources();
            added = level.addFreshEntity(box);
            if (!added) throw new IllegalStateException("Could not add assembly entity");
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, 0.6F);
            player.displayClientMessage(Component.translatable("message.spacecraft.assembly_success"), true);
        } catch (Exception | LinkageError error) {
            LOGGER.error("Could not assemble physics object", error);
            if (!added) {
                if (removedStone) level.setBlock(target, Blocks.STONE.defaultBlockState(), 3);
                if (removedAssembler) level.setBlock(pos, assemblerState, 3);
                if (box != null) box.discard();
            }
            player.displayClientMessage(Component.translatable("message.spacecraft.assembly_failed"), true);
        }
    }

}
