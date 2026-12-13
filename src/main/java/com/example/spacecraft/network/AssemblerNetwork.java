package com.example.spacecraft.network;

import com.example.spacecraft.Spacecraft;
import com.example.spacecraft.block.PhysicsAssemblerBlock;
import com.example.spacecraft.block.ChestSnapshot;
import com.example.spacecraft.block.FurnaceSnapshot;
import com.example.spacecraft.block.StorageSnapshot;
import com.example.spacecraft.block.DoorSnapshot;
import net.minecraft.nbt.CompoundTag;
import com.example.spacecraft.entity.PhysicsBoxEntity;
import com.mojang.logging.LogUtils;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.GlassBlock;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.GravelBlock;
import net.minecraft.world.level.block.SandBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.Entity;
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
    private static final String PROTOCOL = "7";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(Spacecraft.MOD_ID, "main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private AssemblerNetwork() { }

    public static void register() {
        CHANNEL.registerMessage(0, SetLever.class, SetLever::encode, SetLever::decode, SetLever::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, SetEntityLever.class, SetEntityLever::encode, SetEntityLever::decode, SetEntityLever::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(2, RiderMovement.class, RiderMovement::encode, RiderMovement::decode, RiderMovement::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    public static void sendRiderMovement(int id, UUID uuid, Vec3 local, int support, double offset, float yaw, float pitch) {
        CHANNEL.sendToServer(new RiderMovement(id, uuid, local.x, local.y, local.z, support, offset, yaw, pitch));
    }

    private record RiderMovement(int id, UUID uuid, double x, double y, double z, int support, double offset, float yaw, float pitch) {
        void encode(FriendlyByteBuf b) {
            b.writeVarInt(id); b.writeUUID(uuid); b.writeDouble(x); b.writeDouble(y); b.writeDouble(z); b.writeVarInt(support); b.writeDouble(offset); b.writeFloat(yaw); b.writeFloat(pitch);
        }
        static RiderMovement decode(FriendlyByteBuf b) {
            return new RiderMovement(b.readVarInt(), b.readUUID(), b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt(), b.readDouble(), b.readFloat(), b.readFloat());
        }
        static void handle(RiderMovement message, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> {
                ServerPlayer player = context.getSender();
                if (player == null) return;
                Entity found = player.serverLevel().getEntity(message.id);
                boolean accepted = found instanceof PhysicsBoxEntity box && box.getUUID().equals(message.uuid)
                    && box.handleRiderMovement(player, new Vec3(message.x, message.y, message.z), message.support, message.offset, message.yaw, message.pitch);
                if (!accepted && player.isAlive()) {
                    if (RiderDiagnostics.ENABLED) RiderDiagnostics.REJECTED.incrementAndGet();
                    // Restore authority on stale body IDs, dismount races or invalid/untrusted packets.
                    player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
                }
            });
            context.setPacketHandled(true);
        }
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
    static void assemble(ServerPlayer player, BlockPos pos, BlockState assemblerState) {
        var level = player.serverLevel();
        Direction facing = assemblerState.getValue(PhysicsAssemblerBlock.FACING);
        BlockPos target = pos.relative(facing.getOpposite());
        if (!level.hasChunkAt(target) || !level.mayInteract(player, target)) {
            player.displayClientMessage(Component.translatable("message.spacecraft.assembly_unsupported"), true);
            return;
        }
        BlockState carried = level.getBlockState(target);
        if (!isSupportedBlock(level, target, carried)
                || !level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(target), e -> e.isAlive() && !e.isSpectator()).isEmpty()
                || !level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(pos), e -> e.isAlive() && !e.isSpectator()).isEmpty()) {
            player.displayClientMessage(Component.translatable("message.spacecraft.assembly_unsupported"), true);
            return;
        }
        BlockPos extra = ChestSnapshot.isDouble(carried) ? ChestSnapshot.partnerPos(target, carried)
            : DoorSnapshot.isDoor(carried) ? target.relative(DoorSnapshot.partnerDirection(carried)) : null;
        BlockState extraState = extra == null ? null : ChestSnapshot.isDouble(carried)
            ? ChestSnapshot.partnerState(carried) : DoorSnapshot.partnerState(carried);
        if (extra != null && (!level.mayInteract(player, extra) || extra.equals(pos)
                || !level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(extra), e -> e.isAlive() && !e.isSpectator()).isEmpty())) {
            player.displayClientMessage(Component.translatable("message.spacecraft.assembly_unsupported"), true);
            return;
        }
        PhysicsBoxEntity box = null;
        boolean removedAssembler = false, removedBlock = false, removedExtra = false, added = false, chestDetached = false, extraDetached = false;
        CompoundTag chestData = null, extraData = null;
        try {
            box = Spacecraft.PHYSICS_BOX.get().create(level);
            if (box == null) throw new IllegalStateException("Could not create assembly");
            box.moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0, 0);
            box.configureAssembly(facing, target, pos, carried);
            if (ChestSnapshot.isChest(carried) || FurnaceSnapshot.isFurnace(carried) || StorageSnapshot.isStorage(carried)) {
                chestData = ChestSnapshot.isChest(carried) ? ChestSnapshot.capture(level, target, carried)
                    : FurnaceSnapshot.isFurnace(carried) ? FurnaceSnapshot.capture(level, target, carried)
                    : StorageSnapshot.capture(level, target, carried);
                box.setCarriedBlockEntityData(chestData);
                if (extra != null) {
                    extraData = ChestSnapshot.captureHalf(level, extra, extraState);
                    box.setExtraChestData(extraData);
                }
            }
            // Allocate physics first; failure leaves both original blocks untouched.
            box.initializePhysics();
            if (!level.getBlockState(pos).equals(assemblerState) || !level.getBlockState(target).equals(carried)
                    || (extra != null && !level.getBlockState(extra).equals(extraState)))
                throw new IllegalStateException("Source blocks changed");
            removedAssembler = level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            if (!removedAssembler) throw new IllegalStateException("Could not remove assembler");
            if (!level.getBlockState(target).equals(carried) || (extra != null && !level.getBlockState(extra).equals(extraState)))
                throw new IllegalStateException("Source blocks changed after removing assembler");
            if (chestData != null) {
                ChestSnapshot.detach(level, target);
                chestDetached = true;
            }
            if (extra != null && ChestSnapshot.isDouble(carried)) {
                ChestSnapshot.detach(level, extra);
                extraDetached = true;
            }
            // Suppress intermediate neighbor shape updates until both chest halves are removed.
            removedBlock = level.setBlock(target, Blocks.AIR.defaultBlockState(), extra == null ? 3 : 18);
            if (!removedBlock) throw new IllegalStateException("Could not remove block");
            if (extra != null) {
                removedExtra = level.setBlock(extra, Blocks.AIR.defaultBlockState(), 18);
                if (!removedExtra) throw new IllegalStateException("Could not remove chest partner");
                level.updateNeighborsAt(target, Blocks.AIR);
                level.updateNeighborsAt(extra, Blocks.AIR);
            }
            box.clearIgnoredSources();
            added = level.addFreshEntity(box);
            if (!added) throw new IllegalStateException("Could not add assembly entity");
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, 0.6F);
            player.displayClientMessage(Component.translatable("message.spacecraft.assembly_success"), true);
        } catch (Exception | LinkageError error) {
            LOGGER.error("Could not assemble physics object", error);
            if (!added) {
                try {
                    if (removedBlock || level.getBlockState(target).isAir()) level.setBlock(target, carried, extra == null ? 3 : 18);
                    if (extra != null && (removedExtra || level.getBlockState(extra).isAir())) level.setBlock(extra, extraState, 18);
                    if (chestDetached) {
                        if (ChestSnapshot.isChest(carried)) ChestSnapshot.restoreData(level, target, carried, chestData);
                        else if (FurnaceSnapshot.isFurnace(carried)) FurnaceSnapshot.restoreData(level, target, carried, chestData);
                        else StorageSnapshot.restoreData(level, target, carried, chestData);
                    }
                    if (extraDetached) ChestSnapshot.restoreData(level, extra, extraState, extraData);
                    if (removedAssembler) level.setBlock(pos, assemblerState, 3);
                    if (box != null) box.discard();
                } catch (Exception rollbackError) {
                    LOGGER.error("Assembly rollback failed; preserving the physics entity if possible", rollbackError);
                    if (box != null && !box.isAddedToWorld()) level.addFreshEntity(box);
                }
            }
            player.displayClientMessage(Component.translatable("message.spacecraft.assembly_failed"), true);
        }
    }

    /** Explicitly allow tested vanilla shapes; multi-part blocks and unknown mod callbacks remain excluded. */
    private static boolean isSupportedBlock(net.minecraft.server.level.ServerLevel level, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        Class<?> type = block.getClass();
        boolean singleChest = ChestSnapshot.isChest(state) && ChestSnapshot.canTake(level, pos, state);
        boolean knownType = type == Block.class || type == RotatedPillarBlock.class || type == StairBlock.class
            || type == SlabBlock.class || type == GlassBlock.class || type == StainedGlassBlock.class
            || type == DropExperienceBlock.class || type == TorchBlock.class || type == WallTorchBlock.class
            || type == LanternBlock.class || type == TrapDoorBlock.class || type == SandBlock.class || type == GravelBlock.class || type == FallingBlock.class;
        if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft") || state.isAir()
            || !state.getFluidState().isEmpty() || state.getDestroySpeed(level, pos) < 0
            || !state.canSurvive(level, pos) || (state.getCollisionShape(level, pos).isEmpty()
                && (!(type == TorchBlock.class || type == WallTorchBlock.class || type == LanternBlock.class)
                    || state.getShape(level, pos).isEmpty()))) return false;
        if (singleChest || state.is(Blocks.CRAFTING_TABLE) || FurnaceSnapshot.canTake(level, pos, state)
                || StorageSnapshot.canTake(level, pos, state) || DoorSnapshot.canTake(level, pos, state)) return true;
        return knownType && !state.hasBlockEntity() && level.getBlockEntity(pos) == null
            && state.getRenderShape() == RenderShape.MODEL;
    }

}
