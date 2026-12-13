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

    public static boolean canTake(ServerLevel level, BlockPos pos, BlockState state) {
        return isChest(state) && state.getValue(ChestBlock.TYPE) == ChestType.SINGLE
            && state.getFluidState().isEmpty() && level.getBlockEntity(pos) instanceof ChestBlockEntity
            && ChestBlockEntity.getOpenCount(level, pos) == 0;
    }

    public static boolean canPlace(ServerLevel level, BlockPos pos, BlockState state) {
        if (!isChest(state) || state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) return false;
        // Do not silently merge or modify a neighboring chest on restore.
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(pos.relative(direction)).is(state.getBlock())) return false;
        }
        return true;
    }

    public static CompoundTag capture(ServerLevel level, BlockPos pos, BlockState state) {
        if (!canTake(level, pos, state)) throw new IllegalStateException("Chest must be single and closed");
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
