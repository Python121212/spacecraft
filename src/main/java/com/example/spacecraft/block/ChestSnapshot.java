package com.example.spacecraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.core.Direction;

/** Single vanilla chest snapshots only; never sync private contents to clients. */
public final class ChestSnapshot {
    private ChestSnapshot() { }

    public static boolean isChest(BlockState state) { return state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST); }

    public static boolean isDouble(BlockState state) {
        return isChest(state) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE;
    }

    public static BlockState partnerState(BlockState state) {
        if (!isDouble(state)) throw new IllegalArgumentException("Not a double chest");
        return state.setValue(ChestBlock.TYPE, state.getValue(ChestBlock.TYPE).getOpposite());
    }

    public static BlockPos partnerPos(BlockPos pos, BlockState state) {
        return pos.relative(ChestBlock.getConnectedDirection(state));
    }

    private static boolean availableHalf(ServerLevel level, BlockPos pos, BlockState state) {
        return level.hasChunkAt(pos) && level.getBlockState(pos).equals(state) && state.getFluidState().isEmpty()
            && level.getBlockEntity(pos) instanceof ChestBlockEntity && ChestBlockEntity.getOpenCount(level, pos) == 0;
    }

    public static boolean canTake(ServerLevel level, BlockPos pos, BlockState state) {
        if (!isChest(state) || !availableHalf(level, pos, state)) return false;
        return !isDouble(state) || availableHalf(level, partnerPos(pos, state), partnerState(state));
    }

    public static boolean canPlace(ServerLevel level, BlockPos pos, BlockState state) {
        if (!isChest(state)) return false;
        BlockPos partner = isDouble(state) ? partnerPos(pos, state) : null;
        // Never merge with a third chest or change another chest's state.
        for (BlockPos half : partner == null ? new BlockPos[]{pos} : new BlockPos[]{pos, partner}) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos neighbor = half.relative(direction);
                if (neighbor.equals(pos) || neighbor.equals(partner)) continue;
                if (!level.hasChunkAt(neighbor) || level.getBlockState(neighbor).is(state.getBlock())) return false;
            }
        }
        return true;
    }

    public static CompoundTag capture(ServerLevel level, BlockPos pos, BlockState state) {
        if (!canTake(level, pos, state)) throw new IllegalStateException("Chest must be closed and complete");
        return captureHalf(level, pos, state);
    }

    public static CompoundTag captureHalf(ServerLevel level, BlockPos pos, BlockState state) {
        if (!availableHalf(level, pos, state)) throw new IllegalStateException("Chest half is unavailable");
        BlockEntity be = level.getBlockEntity(pos);
        CompoundTag data = be.saveWithFullMetadata();
        if (!(BlockEntity.loadStatic(pos, state, data.copy()) instanceof ChestBlockEntity))
            throw new IllegalStateException("Chest snapshot could not be read back");
        return data;
    }

    public static void detach(ServerLevel level, BlockPos pos) {
        // Remove the block entity before changing the block so ChestBlock.onRemove cannot drop items.
        level.getChunkAt(pos).removeBlockEntity(pos);
    }

    public static void restoreData(ServerLevel level, BlockPos pos, BlockState state, CompoundTag data) {
        if (data == null || !level.getBlockState(pos).equals(state)) throw new IllegalStateException("Missing chest or snapshot");
        BlockEntity restored = BlockEntity.loadStatic(pos, state, data.copy());
        if (!(restored instanceof ChestBlockEntity)) throw new IllegalStateException("Invalid chest data");
        // The block may have an automatically created empty block entity; replace it.
        level.getChunkAt(pos).removeBlockEntity(pos);
        level.setBlockEntity(restored);
        if (level.getBlockEntity(pos) != restored) throw new IllegalStateException("Could not restore chest data");
        restored.setChanged();
    }
}
