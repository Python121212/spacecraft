package com.example.spacecraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Restrict snapshots to the three vanilla furnace block entity types. */
public final class FurnaceSnapshot {
    private FurnaceSnapshot() { }
    public static boolean isFurnace(BlockState state) {
        return state.is(Blocks.FURNACE) || state.is(Blocks.BLAST_FURNACE) || state.is(Blocks.SMOKER);
    }
    public static boolean canTake(ServerLevel level, BlockPos pos, BlockState state) {
        var entity = level.getBlockEntity(pos);
        return isFurnace(state) && entity instanceof AbstractFurnaceBlockEntity
            && level.players().stream().noneMatch(p -> p.containerMenu.slots.stream().anyMatch(slot -> slot.container == entity));
    }
    public static CompoundTag capture(ServerLevel level, BlockPos pos, BlockState state) {
        if (!canTake(level, pos, state)) throw new IllegalStateException("Invalid furnace");
        CompoundTag data = level.getBlockEntity(pos).saveWithFullMetadata();
        if (!(BlockEntity.loadStatic(pos, state, data.copy()) instanceof AbstractFurnaceBlockEntity))
            throw new IllegalStateException("Invalid furnace snapshot");
        return data;
    }
    public static void restoreData(ServerLevel level, BlockPos pos, BlockState state, CompoundTag data) {
        if (!isFurnace(state) || data == null || !level.getBlockState(pos).equals(state)) throw new IllegalStateException("Missing furnace snapshot");
        BlockEntity restored = BlockEntity.loadStatic(pos, state, data.copy());
        if (!(restored instanceof AbstractFurnaceBlockEntity)) throw new IllegalStateException("Invalid furnace data");
        level.getChunkAt(pos).removeBlockEntity(pos);
        level.setBlockEntity(restored);
        if (level.getBlockEntity(pos) != restored) throw new IllegalStateException("Could not restore furnace data");
        restored.setChanged();
    }
}
