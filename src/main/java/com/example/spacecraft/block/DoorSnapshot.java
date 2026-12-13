package com.example.spacecraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Only complete vanilla door pairs are handled; the second state is derivable from the first. */
public final class DoorSnapshot {
    private DoorSnapshot() { }
    public static boolean isDoor(BlockState state) { return state.getBlock().getClass() == DoorBlock.class; }
    public static Direction partnerDirection(BlockState state) {
        return state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN;
    }
    public static BlockState partnerState(BlockState state) {
        return state.setValue(DoorBlock.HALF, state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }
    public static boolean canTake(ServerLevel level, BlockPos pos, BlockState state) {
        if (!isDoor(state)) return false;
        BlockPos other = pos.relative(partnerDirection(state));
        return level.hasChunkAt(other) && level.getBlockState(other).equals(partnerState(state))
            && !state.hasBlockEntity() && !level.getBlockState(other).hasBlockEntity();
    }
    public static boolean canPlace(ServerLevel level, BlockPos pos, BlockState state) {
        BlockPos lower = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
        BlockState lowerState = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? state : partnerState(state);
        return level.hasChunkAt(lower.below()) && lowerState.canSurvive(level, lower);
    }
}
