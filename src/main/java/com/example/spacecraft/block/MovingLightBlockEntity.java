package com.example.spacecraft.block;

import com.example.spacecraft.Spacecraft;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Short leases are deliberately not persisted: orphaned proxies self-remove on chunk load. */
public final class MovingLightBlockEntity extends BlockEntity {
    private record Lease(int light, long until) { }
    private final Map<UUID, Lease> leases = new HashMap<>();
    public MovingLightBlockEntity(BlockPos pos, BlockState state) { super(Spacecraft.MOVING_LIGHT_ENTITY.get(), pos, state); }
    public void renew(UUID owner, int light, long now) {
        leases.put(owner, new Lease(Math.max(1, Math.min(15, light)), now + 5));
        refresh();
    }
    public void release(UUID owner) { leases.remove(owner); refresh(); }
    private void refresh() {
        if (!(level instanceof ServerLevel server) || !server.getBlockState(worldPosition).is(Spacecraft.MOVING_LIGHT.get())) return;
        leases.values().removeIf(lease -> lease.until() < server.getGameTime());
        int light = leases.values().stream().mapToInt(Lease::light).max().orElse(0);
        if (light == 0) server.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), 3);
        else if (server.getBlockState(worldPosition).getValue(MovingLightBlock.LIGHT) != light)
            server.setBlock(worldPosition, server.getBlockState(worldPosition).setValue(MovingLightBlock.LIGHT, light), 3);
    }
    public static void tick(Level level, BlockPos pos, BlockState state, MovingLightBlockEntity blockEntity) { blockEntity.refresh(); }
}
