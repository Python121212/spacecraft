package com.example.spacecraft.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.entity.PartEntity;

/** Non-rendered Forge multipart entity used only for per-shape Minecraft collisions. */
public final class AssemblyCollisionPart extends PartEntity<PhysicsBoxEntity> {
    private boolean active;
    AssemblyCollisionPart(PhysicsBoxEntity parent) { super(parent); disableShape(); }
    void setShape(AABB box) {
        active = true;
        setPos((box.minX + box.maxX) * 0.5, box.minY, (box.minZ + box.maxZ) * 0.5);
        // Client entity positions are quantized and arrive later than the server's physics pose.
        // Leave a small headroom on the server so normal client-side walking on top is not
        // mistaken for moving into a new collider and forcibly rolled back.
        double headroom = level().isClientSide ? 0.0 : Math.min(1.0 / 32.0, (box.maxY - box.minY) * 0.25);
        setBoundingBox(new AABB(box.minX, box.minY, box.minZ, box.maxX, box.maxY - headroom, box.maxZ));
    }
    void disableShape() { active = false; setBoundingBox(new AABB(0, 0, 0, 0, 0, 0)); }
    @Override public boolean canBeCollidedWith() { return active && !getParent().isRemoved() && !getParent().collisionPartsSuppressed(); }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void defineSynchedData() { }
    @Override protected void readAdditionalSaveData(CompoundTag tag) { }
    @Override protected void addAdditionalSaveData(CompoundTag tag) { }
}
