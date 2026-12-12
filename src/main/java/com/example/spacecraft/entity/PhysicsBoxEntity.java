package com.example.spacecraft.entity;

import com.example.spacecraft.physics.RapierNative;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.network.NetworkHooks;
import org.slf4j.Logger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Experimental single box; terrain is a static, local surface snapshot, not a full moving world. */
public class PhysicsBoxEntity extends Entity {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final EntityDataAccessor<Float> QX = SynchedEntityData.defineId(PhysicsBoxEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> QY = SynchedEntityData.defineId(PhysicsBoxEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> QZ = SynchedEntityData.defineId(PhysicsBoxEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> QW = SynchedEntityData.defineId(PhysicsBoxEntity.class, EntityDataSerializers.FLOAT);
    private long physicsHandle;
    private double anchorX, anchorY, anchorZ;

    public PhysicsBoxEntity(EntityType<? extends PhysicsBoxEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(QX, 0.0F);
        entityData.define(QY, 0.0F);
        entityData.define(QZ, 0.0F);
        entityData.define(QW, 1.0F);
    }

    public float qx() { return entityData.get(QX); }
    public float qy() { return entityData.get(QY); }
    public float qz() { return entityData.get(QZ); }
    public float qw() { return entityData.get(QW); }

    /** Recreates a fresh, stationary physics state after chunk/world reload. */
    public void initializePhysics() throws IOException {
        if (level().isClientSide || physicsHandle != 0) return;
        RapierNative.load();
        anchorX = getX();
        anchorY = getY() + 0.5;
        anchorZ = getZ();
        List<Double> coords = new ArrayList<>();
        BlockPos origin = BlockPos.containing(anchorX, anchorY, anchorZ);
        int top = Math.min(level().getMaxBuildHeight() - 1, origin.getY() + 2);
        int bottom = Math.max(level().getMinBuildHeight(), origin.getY() - 32);
        for (int x = origin.getX() - 3; x <= origin.getX() + 3; x++) {
            for (int z = origin.getZ() - 3; z <= origin.getZ() + 3; z++) {
                for (int y = top; y >= bottom; y--) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level().hasChunkAt(pos)) break;
                    var shape = level().getBlockState(pos).getCollisionShape(level(), pos);
                    if (shape.isEmpty()) continue;
                    for (AABB box : shape.toAabbs()) {
                        if (coords.size() >= 512 * 6) throw new IllegalStateException("Too many terrain shapes");
                        coords.add(box.minX + x - anchorX); coords.add(box.minY + y - anchorY); coords.add(box.minZ + z - anchorZ);
                        coords.add(box.maxX + x - anchorX); coords.add(box.maxY + y - anchorY); coords.add(box.maxZ + z - anchorZ);
                    }
                    break; // Only the uppermost collision shape per column is captured.
                }
            }
        }
        if (coords.isEmpty()) throw new IllegalStateException("No nearby terrain surface found within 32 blocks below the box");
        double[] terrain = new double[coords.size()];
        for (int i = 0; i < terrain.length; i++) terrain[i] = coords.get(i);
        physicsHandle = RapierNative.createBoxWorld(terrain);
        if (physicsHandle == 0) throw new IllegalStateException("Could not create physics world");
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        try {
            initializePhysics();
            double[] pose = RapierNative.stepBoxWorld(physicsHandle);
            if (pose == null || pose.length != 7) throw new IllegalStateException("Invalid physics pose");
            for (double value : pose) if (!Double.isFinite(value)) throw new IllegalStateException("Non-finite physics pose");
            setPos(anchorX + pose[0], anchorY + pose[1] - 0.5, anchorZ + pose[2]);
            entityData.set(QX, (float) pose[3]); entityData.set(QY, (float) pose[4]);
            entityData.set(QZ, (float) pose[5]); entityData.set(QW, (float) pose[6]);
            if (getY() < level().getMinBuildHeight() - 16) discard();
        } catch (Exception | LinkageError error) {
            LOGGER.error("Physics box failed and was removed", error);
            discard();
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && physicsHandle != 0) {
            try { RapierNative.destroyBoxWorld(physicsHandle); }
            catch (Exception | LinkageError error) { LOGGER.error("Could not release physics box", error); }
            physicsHandle = 0;
        }
        super.remove(reason);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) { }
    @Override protected void addAdditionalSaveData(CompoundTag tag) { }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
