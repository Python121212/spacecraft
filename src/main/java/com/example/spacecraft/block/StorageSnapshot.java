package com.example.spacecraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.DropperBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Explicit vanilla inventory types; never sync container NBT to clients. */
public final class StorageSnapshot {
    private StorageSnapshot() { }
    public static boolean isStorage(BlockState state) {
        return state.is(Blocks.BARREL) || state.is(Blocks.DISPENSER) || state.is(Blocks.DROPPER) || state.is(Blocks.HOPPER);
    }
    public static boolean matches(BlockState state, BlockEntity entity) {
        return state.is(Blocks.BARREL) && entity instanceof BarrelBlockEntity
            || state.is(Blocks.DISPENSER) && entity != null && entity.getClass() == DispenserBlockEntity.class
            || state.is(Blocks.DROPPER) && entity instanceof DropperBlockEntity
            || state.is(Blocks.HOPPER) && entity instanceof HopperBlockEntity;
    }
    public static boolean canTake(ServerLevel level, BlockPos pos, BlockState state) {
        BlockEntity entity = level.getBlockEntity(pos);
        return isStorage(state) && matches(state, entity)
            && (!state.is(Blocks.BARREL) || !state.getValue(BarrelBlock.OPEN))
            && level.players().stream().noneMatch(p -> p.containerMenu.slots.stream().anyMatch(slot -> slot.container == entity));
    }
    public static CompoundTag capture(ServerLevel level, BlockPos pos, BlockState state) {
        if (!canTake(level, pos, state)) throw new IllegalStateException("Storage must be closed and valid");
        CompoundTag data = level.getBlockEntity(pos).saveWithFullMetadata();
        if (!matches(state, BlockEntity.loadStatic(pos, state, data.copy()))) throw new IllegalStateException("Invalid storage snapshot");
        return data;
    }
    public static void restoreData(ServerLevel level, BlockPos pos, BlockState state, CompoundTag data) {
        if (data == null || !level.getBlockState(pos).equals(state)) throw new IllegalStateException("Missing storage snapshot");
        BlockEntity restored = BlockEntity.loadStatic(pos, state, data.copy());
        if (!matches(state, restored) || !(restored instanceof RandomizableContainerBlockEntity)) throw new IllegalStateException("Invalid storage type");
        level.getChunkAt(pos).removeBlockEntity(pos);
        level.setBlockEntity(restored);
        if (level.getBlockEntity(pos) != restored) throw new IllegalStateException("Could not restore storage data");
        restored.setChanged();
    }
}
