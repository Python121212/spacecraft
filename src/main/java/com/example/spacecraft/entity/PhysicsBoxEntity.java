package com.example.spacecraft.entity;

import com.example.spacecraft.physics.RapierNative;
import com.example.spacecraft.network.RiderDiagnostics;
import com.example.spacecraft.sablebackport.math.Pose3d;
import com.example.spacecraft.Spacecraft;
import com.example.spacecraft.block.PhysicsAssemblerBlock;
import com.example.spacecraft.block.ChestSnapshot;
import com.example.spacecraft.block.FurnaceSnapshot;
import com.example.spacecraft.block.StorageSnapshot;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import com.example.spacecraft.block.DoorSnapshot;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import com.example.spacecraft.block.MovingLightBlock;
import com.example.spacecraft.block.MovingLightBlockEntity;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import com.example.spacecraft.client.AssemblerScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraftforge.entity.PartEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.slf4j.Logger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Experimental single box; terrain is a periodically updated surface snapshot. */
public class PhysicsBoxEntity extends Entity {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final EntityDataAccessor<BlockState> CARRIED_BLOCK = SynchedEntityData.defineId(PhysicsBoxEntity.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<Boolean> ASSEMBLED = SynchedEntityData.defineId(PhysicsBoxEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> ASSEMBLER_FACING = SynchedEntityData.defineId(PhysicsBoxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> QX = SynchedEntityData.defineId(PhysicsBoxEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> QY = SynchedEntityData.defineId(PhysicsBoxEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> QZ = SynchedEntityData.defineId(PhysicsBoxEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> QW = SynchedEntityData.defineId(PhysicsBoxEntity.class, EntityDataSerializers.FLOAT);
    private long physicsHandle;
    private double anchorX, anchorY, anchorZ;
    private BlockPos terrainOrigin;
    private BlockPos lightProxyPos;
    private double[] terrainSnapshot;
    private BlockPos ignoredTarget, ignoredAssembler, ignoredExtra;
    private boolean physicsFaulted;
    private static final int MAX_COLLISION_PARTS = 64;
    private final AssemblyCollisionPart[] collisionParts = new AssemblyCollisionPart[MAX_COLLISION_PARTS];
    private boolean suppressCollisionParts;
    private double[] previousCollisionCenter, previousCollisionRotation;
    // Snapshot of the same pose that produced previousCollisionBoxes, never the newer network pose.
    private final Pose3d previousCollisionPose = new Pose3d();
    private AABB[] previousCollisionBoxes = new AABB[0];
    private boolean clientPositionPending;
    private double clientTargetX, clientTargetY, clientTargetZ;
    private double[] renderPreviousRotation = {0, 0, 0, 1};
    // Server-only: never synchronize container contents to clients through entity data.
    private CompoundTag carriedBlockEntityData;
    private CompoundTag extraChestData;
    private MovingChestInventory movingChest;
    private MovingFurnace movingFurnace;
    private MovingStorageInventory movingStorage;

    public PhysicsBoxEntity(EntityType<? extends PhysicsBoxEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        for (int i = 0; i < collisionParts.length; i++) collisionParts[i] = new AssemblyCollisionPart(this);
        // Like the ender dragon, reserve contiguous IDs for multipart entities on both sides.
        setId(ENTITY_COUNTER.getAndAdd(collisionParts.length + 1) + 1);
    }

    @Override public void setId(int id) {
        super.setId(id);
        if (collisionParts != null) for (int i = 0; i < collisionParts.length; i++)
            if (collisionParts[i] != null) collisionParts[i].setId(id + i + 1);
    }
    @Override public boolean isMultipartEntity() { return true; }
    @Override public PartEntity<?>[] getParts() { return collisionParts; }
    boolean collisionPartsSuppressed() { return suppressCollisionParts; }

    @Override
    protected void defineSynchedData() {
        entityData.define(CARRIED_BLOCK, Blocks.STONE.defaultBlockState());
        entityData.define(ASSEMBLED, false);
        entityData.define(ASSEMBLER_FACING, Direction.UP.get3DDataValue());
        entityData.define(QX, 0.0F);
        entityData.define(QY, 0.0F);
        entityData.define(QZ, 0.0F);
        entityData.define(QW, 1.0F);
    }

    public BlockState carriedBlock() { return entityData.get(CARRIED_BLOCK); }
    public boolean isAssembled() { return entityData.get(ASSEMBLED); }
    public Direction assemblerFacing() { return Direction.from3DDataValue(entityData.get(ASSEMBLER_FACING)); }

    /** Must be called before initialization, while the original blocks still exist. */
    public void configureAssembly(Direction facing, BlockPos target, BlockPos assembler, BlockState carried) {
        if (physicsHandle != 0) throw new IllegalStateException("Physics is already initialized");
        entityData.set(ASSEMBLED, true);
        entityData.set(CARRIED_BLOCK, carried);
        entityData.set(ASSEMBLER_FACING, facing.get3DDataValue());
        ignoredTarget = target.immutable();
        ignoredAssembler = assembler.immutable();
        ignoredExtra = ChestSnapshot.isDouble(carried) ? ChestSnapshot.partnerPos(target, carried)
            : DoorSnapshot.isDoor(carried) ? target.relative(DoorSnapshot.partnerDirection(carried)) : null;
    }

    public void setCarriedBlockEntityData(CompoundTag tag) { carriedBlockEntityData = tag == null ? null : tag.copy(); movingChest = null; movingFurnace = null; movingStorage = null; }
    void updateCarriedBlockEntityData(CompoundTag tag) { carriedBlockEntityData = tag.copy(); }
    public CompoundTag carriedBlockEntityData() { return carriedBlockEntityData == null ? null : carriedBlockEntityData.copy(); }

    public boolean hasDoubleChest() { return ChestSnapshot.isDouble(carriedBlock()); }
    public boolean hasExtraPart() { return hasDoubleChest() || DoorSnapshot.isDoor(carriedBlock()); }
    public Direction extraPartDirection() { return hasDoubleChest() ? net.minecraft.world.level.block.ChestBlock.getConnectedDirection(carriedBlock())
        : DoorSnapshot.isDoor(carriedBlock()) ? DoorSnapshot.partnerDirection(carriedBlock()) : Direction.UP; }
    public BlockState extraPartState() { return hasDoubleChest() ? ChestSnapshot.partnerState(carriedBlock()) : DoorSnapshot.partnerState(carriedBlock()); }
    public void setExtraChestData(CompoundTag tag) { extraChestData = tag == null ? null : tag.copy(); movingChest = null; }
    void updateExtraChestData(CompoundTag tag) { extraChestData = tag.copy(); }
    public CompoundTag extraChestData() { return extraChestData == null ? null : extraChestData.copy(); }

    public void clearIgnoredSources() { ignoredTarget = null; ignoredAssembler = null; ignoredExtra = null; }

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
        terrainOrigin = BlockPos.containing(anchorX, anchorY, anchorZ);
        terrainSnapshot = captureTerrain(terrainOrigin);
        if (terrainSnapshot.length == 0) throw new IllegalStateException("No nearby terrain surface found within 32 blocks below the box");
        physicsHandle = isAssembled()
            ? RapierNative.createVoxelBoxWorld(terrainSnapshot, carriedCollisionBoxes(), assemblerCollisionBoxes())
            : RapierNative.createBoxWorld(terrainSnapshot);
        if (physicsHandle == 0) throw new IllegalStateException("Could not create physics world");
    }

    private double[] carriedCollisionBoxes() {
        BlockPos pos = BlockPos.containing(getX(), getY() + 0.5, getZ());
        List<Double> boxes = new ArrayList<>();
        addCollisionBoxes(boxes, carriedBlock(), pos, 0, 0, 0);
        if (hasExtraPart()) {
            Direction d = extraPartDirection();
            addCollisionBoxes(boxes, extraPartState(), pos.relative(d), d.getStepX(), d.getStepY(), d.getStepZ());
        }
        double[] result = new double[boxes.size()];
        for (int i = 0; i < result.length; i++) result[i] = boxes.get(i);
        return result;
    }

    private void addCollisionBoxes(List<Double> result, BlockState state, BlockPos pos, int x, int y, int z) {
        var shape = state.getCollisionShape(level(), pos);
        // Small non-colliding lights need an approximate physical body for the prototype.
        if (shape.isEmpty() && (state.getBlock().getClass() == net.minecraft.world.level.block.TorchBlock.class
                || state.getBlock().getClass() == net.minecraft.world.level.block.WallTorchBlock.class
                || state.getBlock().getClass() == net.minecraft.world.level.block.LanternBlock.class)) shape = state.getShape(level(), pos);
        for (AABB b : shape.toAabbs()) {
            result.add(x + b.minX - 0.5); result.add(y + b.minY - 0.5); result.add(z + b.minZ - 0.5);
            result.add(x + b.maxX - 0.5); result.add(y + b.maxY - 0.5); result.add(z + b.maxZ - 0.5);
        }
    }

    private double[] assemblerCollisionBoxes() {
        Direction direction = assemblerFacing();
        BlockState state = Spacecraft.PHYSICS_ASSEMBLER.get().defaultBlockState()
            .setValue(PhysicsAssemblerBlock.FACING, direction).setValue(PhysicsAssemblerBlock.LEVER_UP, true);
        BlockPos pos = BlockPos.containing(getX(), getY() + 0.5, getZ()).relative(direction);
        List<AABB> shapes = state.getCollisionShape(level(), pos).toAabbs();
        double[] result = new double[shapes.size() * 6];
        int i = 0;
        for (AABB box : shapes) {
            result[i++] = direction.getStepX() + box.minX - 0.5;
            result[i++] = direction.getStepY() + box.minY - 0.5;
            result[i++] = direction.getStepZ() + box.minZ - 0.5;
            result[i++] = direction.getStepX() + box.maxX - 0.5;
            result[i++] = direction.getStepY() + box.maxY - 0.5;
            result[i++] = direction.getStepZ() + box.maxZ - 0.5;
        }
        return result;
    }

    /** Capture uppermost block collision shapes; coordinates are relative to the fixed anchor. */
    private double[] captureTerrain(BlockPos origin) {
        List<Double> coords = new ArrayList<>();
        int top = Math.min(level().getMaxBuildHeight() - 1, origin.getY() + 2);
        int bottom = Math.max(level().getMinBuildHeight(), origin.getY() - 32);
        for (int x = origin.getX() - 3; x <= origin.getX() + 3; x++) {
            for (int z = origin.getZ() - 3; z <= origin.getZ() + 3; z++) {
                for (int y = top; y >= bottom; y--) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level().hasChunkAt(pos)) break;
                    if (pos.equals(ignoredTarget) || pos.equals(ignoredAssembler) || pos.equals(ignoredExtra)) continue;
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
        double[] terrain = new double[coords.size()];
        for (int i = 0; i < terrain.length; i++) terrain[i] = coords.get(i);
        return terrain;
    }

    @Override
    public void tick() {
        super.tick();
        updateAssemblyBounds();
        if (level().isClientSide) {
            if (previousCollisionRotation != null) renderPreviousRotation = previousCollisionRotation.clone();
            if (clientPositionPending) {
                setPos(clientTargetX, clientTargetY, clientTargetZ);
                clientPositionPending = false;
                updateAssemblyBounds();
            }
            updateCollisionParts(true);
            return;
        }
        if (isAssembled() && FurnaceSnapshot.isFurnace(carriedBlock())) {
            try { getMovingFurnace().tickMoving(); }
            catch (Exception error) { LOGGER.error("Moving furnace stopped; retaining saved data", error); }
        }
        updateMovingLight();
        if (physicsFaulted) { updateCollisionParts(false); return; }
        try {
            initializePhysics();
            BlockPos currentOrigin = BlockPos.containing(getX(), getY() + 0.5, getZ());
            if (!currentOrigin.equals(terrainOrigin) || tickCount % 20 == 0) {
                double[] latest = captureTerrain(currentOrigin);
                if (!Arrays.equals(terrainSnapshot, latest)) {
                    RapierNative.updateBoxTerrain(physicsHandle, latest);
                    terrainSnapshot = latest;
                }
                terrainOrigin = currentOrigin;
            }
            double[] pose = RapierNative.stepBoxWorld(physicsHandle);
            if (pose == null || pose.length != 7) throw new IllegalStateException("Invalid physics pose");
            for (double value : pose) if (!Double.isFinite(value)) throw new IllegalStateException("Non-finite physics pose");
            setPos(anchorX + pose[0], anchorY + pose[1] - 0.5, anchorZ + pose[2]);
            entityData.set(QX, (float) pose[3]); entityData.set(QY, (float) pose[4]);
            entityData.set(QZ, (float) pose[5]); entityData.set(QW, (float) pose[6]);
            updateAssemblyBounds();
            updateCollisionParts(true);
            updateMovingLight();
            if (getY() < level().getMinBuildHeight() - 16) {
                if (isAssembled()) {
                    stopPhysics();
                    setPos(getX(), level().getMinBuildHeight() + 1.0, getZ());
                    LOGGER.warn("Assembled object reached the void and was frozen for recovery");
                } else discard();
            }
        } catch (Exception | LinkageError error) {
            if (isAssembled()) {
                LOGGER.error("Assembled physics object was frozen for recovery", error);
                stopPhysics();
                updateCollisionParts(false);
            } else {
                LOGGER.error("Physics box failed and was removed", error);
                discard();
            }
        }
    }

    /** Apply packet positions during entity ticks, so vanilla can interpolate the same motion as riders. */
    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps, boolean teleport) {
        if (!level().isClientSide) { super.lerpTo(x, y, z, yaw, pitch, steps, teleport); return; }
        if (distanceToSqr(x, y, z) > 16.0) {
            super.lerpTo(x, y, z, yaw, pitch, steps, teleport);
            setOldPosAndRot();
            previousCollisionCenter = null;
            previousCollisionBoxes = new AABB[0];
            clientPositionPending = false;
        } else {
            clientTargetX = x; clientTargetY = y; clientTargetZ = z;
            clientPositionPending = true;
            setRot(yaw, pitch);
        }
    }

    public double[] previousRenderRotation() { return renderPreviousRotation; }

    /** Keep the world's light engine informed without overwriting existing blocks or fluids. */
    private void updateMovingLight() {
        if (!(level() instanceof ServerLevel server)) return;
        BlockPos pos = BlockPos.containing(getX(), getY() + 0.5, getZ());
        int light = isAssembled() ? carriedBlock().getLightEmission(server, pos) : 0;
        if (lightProxyPos != null && (!lightProxyPos.equals(pos) || light <= 0)) releaseMovingLight();
        if (light <= 0 || !server.hasChunkAt(pos)) return;
        BlockState state = server.getBlockState(pos);
        if (state.isAir()) {
            if (!server.setBlock(pos, Spacecraft.MOVING_LIGHT.get().defaultBlockState().setValue(MovingLightBlock.LIGHT, light), 3)) return;
        } else if (!state.is(Spacecraft.MOVING_LIGHT.get())) return;
        if (server.getBlockEntity(pos) instanceof MovingLightBlockEntity proxy) {
            proxy.renew(getUUID(), light, server.getGameTime());
            lightProxyPos = pos.immutable();
        }
    }

    private void releaseMovingLight() {
        if (lightProxyPos != null && level() instanceof ServerLevel server && server.hasChunkAt(lightProxyPos)
                && server.getBlockEntity(lightProxyPos) instanceof MovingLightBlockEntity proxy) proxy.release(getUUID());
        lightProxyPos = null;
    }

    private static boolean isEmptyRecoveryCell(BlockState state) {
        return state.isAir() || state.is(Spacecraft.MOVING_LIGHT.get());
    }

    /** Include the moving assembler in the Minecraft selection bounds, on both sides. */
    private void updateAssemblyBounds() {
        if (!isAssembled()) return;
        Direction direction = assemblerFacing();
        Direction extra = extraPartDirection();
        double[] b = AssemblyBounds.rotated(direction.getStepX(), direction.getStepY(), direction.getStepZ(),
            extra.getStepX(), extra.getStepY(), extra.getStepZ(), hasExtraPart(), qx(), qy(), qz(), qw());
        double x = getX(), y = getY() + 0.5, z = getZ();
        setBoundingBox(new AABB(x + b[0], y + b[1], z + b[2], x + b[3], y + b[4], z + b[5]));
    }

    /** Update collision on both logical sides; Minecraft uses axis-aligned multipart bounds. */
    private void updateCollisionParts(boolean carryRiders) {
        double[] center = {getX(), getY() + 0.5, getZ()};
        double[] rotation = CollisionGeometry.quaternion(qx(), qy(), qz(), qw());
        double[] base = isAssembled() ? carriedCollisionBoxes() : new double[]{-.5,-.5,-.5,.5,.5,.5};
        double[] attached = isAssembled() ? assemblerCollisionBoxes() : new double[0];
        int count = (base.length + attached.length) / 6;
        if (count > collisionParts.length) {
            // Never silently turn a large or unknown shape into an invisible solid block.
            LOGGER.warn("Too many assembly collision boxes ({}); player collision disabled", count);
            count = 0;
        }
        AABB[] next = new AABB[count];
        for (int i = 0; i < count; i++) {
            double[] source = i * 6 < base.length ? base : attached;
            int offset = i * 6 < base.length ? i * 6 : i * 6 - base.length;
            double[] b = CollisionGeometry.rotatedBox(source, offset, rotation, center[0], center[1], center[2]);
            next[i] = new AABB(b[0], b[1], b[2], b[3], b[4], b[5]);
        }
        // Find riders against the old pose before changing the parts. Move using vanilla collision
        // resolution while excluding this body, so walls and ceilings still limit the displacement.
        if (carryRiders && previousCollisionCenter != null && previousCollisionBoxes.length > 0) {
            AABB area = previousCollisionBoxes[0];
            for (AABB b : previousCollisionBoxes) area = area.minmax(b);
            for (Entity rider : level().getEntities(this, area.inflate(0.1, 0.25, 0.1), e -> e instanceof net.minecraft.world.entity.LivingEntity && !e.isSpectator() && !e.isPassenger())) {
                // Players send their own absolute movement to the server. Moving them again on the
                // server makes its last-good position disagree and causes repeated corrections.
                if (rider instanceof Player player && (!level().isClientSide || !player.isLocalPlayer())) continue;
                if (level().isClientSide && !(rider instanceof Player)) continue;
                AABB feet = rider.getBoundingBox();
                int support = -1;
                for (int i = 0; i < previousCollisionBoxes.length; i++) {
                    AABB b = previousCollisionBoxes[i];
                    if (feet.maxX > b.minX + 1e-6 && feet.minX < b.maxX - 1e-6 && feet.maxZ > b.minZ + 1e-6 && feet.minZ < b.maxZ - 1e-6
                        && Math.abs(feet.minY - b.maxY) < 0.08 && rider.getDeltaMovement().y <= 0.05) { support = i; break; }
                }
                if (support < 0 || support >= next.length) continue;
                double[] delta = CollisionGeometry.carryPoint(rider.getX(), rider.getY(), rider.getZ(), previousCollisionCenter, previousCollisionRotation, center, rotation);
                // Minecraft stands on the AABB top, not the true rotated surface. Follow that top
                // vertically to avoid embedding the feet in the approximate collision geometry.
                delta[1] = next[support].maxY - previousCollisionBoxes[support].maxY;
                double distanceSq = delta[0]*delta[0] + delta[1]*delta[1] + delta[2]*delta[2];
                // Entity.move with zero/tiny displacement still clears onGround; doing that every
                // tick caused stationary riders to alternate between grounded and falling.
                if (distanceSq <= 1.0e-7 || distanceSq > 1.0) continue;
                boolean wasGrounded = rider.onGround();
                suppressCollisionParts = true;
                try { rider.move(MoverType.SELF, new Vec3(delta[0], delta[1], delta[2])); }
                finally { suppressCollisionParts = false; }
                AABB movedFeet = rider.getBoundingBox(), top = next[support];
                if (wasGrounded && Math.abs(movedFeet.minY - top.maxY) < 0.05
                        && movedFeet.maxX > top.minX && movedFeet.minX < top.maxX
                        && movedFeet.maxZ > top.minZ && movedFeet.minZ < top.maxZ) {
                    rider.setOnGround(true);
                    rider.verticalCollisionBelow = true;
                }
            }
        }
        for (int i = 0; i < collisionParts.length; i++) {
            if (i < count) collisionParts[i].setShape(next[i]); else collisionParts[i].disableShape();
        }
        previousCollisionCenter = center;
        previousCollisionRotation = rotation;
        previousCollisionPose.position().set(center[0], center[1], center[2]);
        previousCollisionPose.orientation().set(rotation[0], rotation[1], rotation[2], rotation[3]);
        previousCollisionBoxes = next;
    }

    /** Full, unshrunk support shapes for matching client and server rider positions. */
    public int riderSupportIndex(AABB feet, double tolerance) {
        if (isRemoved()) return -1;
        int best = -1;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < previousCollisionBoxes.length; i++) {
            AABB box = previousCollisionBoxes[i];
            double distance = Math.abs(feet.minY - box.maxY);
            if (feet.maxX > box.minX + 1e-6 && feet.minX < box.maxX - 1e-6
                    && feet.maxZ > box.minZ + 1e-6 && feet.minZ < box.maxZ - 1e-6
                    && distance <= tolerance && distance < bestDistance) { best = i; bestDistance = distance; }
        }
        return best;
    }
    public boolean supportsRider(AABB feet, double tolerance) { return riderSupportIndex(feet, tolerance) >= 0; }
    public double riderSupportHeight(int index) { return previousCollisionBoxes[index].maxY; }

    /** Use the exact pose that produced the collision boxes, not a newer incoming rotation packet. */
    public Vec3 toLocalPosition(Vec3 world) {
        if (previousCollisionCenter == null) return Vec3.ZERO;
        return previousCollisionPose.transformPositionInverse(world);
    }

    public Vec3 fromLocalPosition(Vec3 local) {
        if (previousCollisionCenter == null) return Vec3.ZERO;
        return previousCollisionPose.transformPosition(local);
    }

    /** Accept only nearby standing riders; vanilla still validates blocks, speed and teleport state. */
    public boolean handleRiderMovement(ServerPlayer player, Vec3 local, int supportIndex, double heightOffset, float yaw, float pitch) {
        if (level().isClientSide || player.level() != level() || !player.isAlive() || player.isSpectator() || player.isPassenger()
                || isRemoved() || previousCollisionCenter == null || supportIndex < 0 || supportIndex >= previousCollisionBoxes.length
                || !Double.isFinite(local.x) || !Double.isFinite(local.y) || !Double.isFinite(local.z)
                || !Double.isFinite(heightOffset) || Math.abs(heightOffset) > 0.08
                || !Float.isFinite(yaw) || !Float.isFinite(pitch) || local.lengthSqr() > 36.0) return false;
        AABB support = previousCollisionBoxes[supportIndex];
        Vec3 rotated = fromLocalPosition(local);
        // Our collision surfaces are world-aligned AABBs. Rotating the client's foot point alone
        // does not land on the server's new AABB top when the body tips. Preserve the measured
        // offset from that top while applying rotation to the horizontal coordinates.
        if (Math.abs(rotated.y - support.maxY) > 0.75) return false;
        Vec3 target = new Vec3(rotated.x, support.maxY + heightOffset, rotated.z);
        if (target.distanceToSqr(player.position()) > 2.25 || !supportsRider(player.getBoundingBox(), 1.0)) return false;
        AABB destination = player.getBoundingBox().move(target.subtract(player.position()));
        if (destination.maxX <= support.minX + 1e-6 || destination.minX >= support.maxX - 1e-6
                || destination.maxZ <= support.minZ + 1e-6 || destination.minZ >= support.maxZ - 1e-6) return false;
        // Validate the whole short path before excluding this body's parts. When the support has
        // rotated upwards since the last packet the player can start inside its new AABB: ignore
        // only that support and other surfaces no higher than its top, not protruding obstacles.
        Vec3 displacement = target.subtract(player.position());
        int samples = Math.max(1, (int) Math.ceil(displacement.length() / 0.05));
        for (int i = 1; i <= samples; i++) {
            AABB pathBox = player.getBoundingBox().move(displacement.scale((double) i / samples)).deflate(1.0e-5);
            for (int j = 0; j < previousCollisionBoxes.length; j++) {
                AABB part = previousCollisionBoxes[j];
                if (j != supportIndex && part.maxY > support.maxY + 0.15 && part.intersects(pathBox)) return false;
            }
        }
        suppressCollisionParts = true;
        try {
            player.connection.handleMovePlayer(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                target.x, target.y, target.z, yaw, pitch, true));
            if (RiderDiagnostics.ENABLED && player.position().distanceToSqr(target) > 1e-6) RiderDiagnostics.CORRECTED.incrementAndGet();
        } finally { suppressCollisionParts = false; }
        return true;
    }

    @Override
    public boolean isPickable() { return !isRemoved(); }

    /** Available only to the explicitly enabled disposable-world integration diagnostic. */
    public void integrationTestImpulse() throws IOException {
        if (!RiderDiagnostics.ENABLED) throw new IllegalStateException("Integration diagnostic is disabled");
        initializePhysics();
        RapierNative.impulseBoxWorld(physicsHandle, 3.0, 0.0, 0.0, 0.0, 0.45, 0.0);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!source.is(DamageTypes.PLAYER_ATTACK) || !(source.getDirectEntity() instanceof Player player) || physicsFaulted) return false;
        if (level().isClientSide) return true;
        try {
            initializePhysics();
            Vec3 look = player.getLookAngle();
            Vec3 horizontal = new Vec3(look.x, 0, look.z);
            if (horizontal.lengthSqr() < 1.0e-6) {
                horizontal = Vec3.directionFromRotation(0, player.getYRot());
            }
            horizontal = horizontal.normalize();
            Vec3 eye = player.getEyePosition();
            Vec3 hit = getBoundingBox().clip(eye, eye.add(look.scale(6.0)))
                .orElse(new Vec3(getX(), getY() + 0.5, getZ()));
            RapierNative.impulseBoxWorld(physicsHandle,
                horizontal.x * 4.0, 0.65, horizontal.z * 4.0,
                hit.x - anchorX, hit.y - anchorY, hit.z - anchorZ);
            return true;
        } catch (Exception | LinkageError error) {
            LOGGER.error("Could not apply physics box impulse", error);
            return false;
        }
    }

    private boolean isAimingAtPart(Player player, boolean assembler) {
        Vec3 eye = player.getEyePosition();
        Vec3 center = new Vec3(getX(), getY() + 0.5, getZ());
        Vec3 start = eye.subtract(center);
        Vec3 end = start.add(player.getLookAngle().scale(6.0));
        double[] a = {start.x, start.y, start.z}, b = {end.x, end.y, end.z};
        double[] base = carriedCollisionBoxes(), attached = assemblerCollisionBoxes();
        return assembler ? AssemblyHitTest.hitsAssembler(a, b, base, attached, qx(), qy(), qz(), qw())
            : AssemblyHitTest.hitsBase(a, b, base, attached, qx(), qy(), qz(), qw());
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!isAssembled() || hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
        if (player.isShiftKeyDown()) {
            if (!level().isClientSide) tryRecover(player);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (isAimingAtPart(player, true)) {
            if (level().isClientSide) DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> AssemblerScreen.openEntity(this));
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (ChestSnapshot.isChest(carriedBlock()) && isAimingAtPart(player, false)) {
            if (!level().isClientSide && player instanceof ServerPlayer serverPlayer) openCarriedChest(serverPlayer);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (carriedBlock().is(Blocks.CRAFTING_TABLE) && isAimingAtPart(player, false)) {
            if (!level().isClientSide && player instanceof ServerPlayer serverPlayer) openCarriedCraftingTable(serverPlayer);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (StorageSnapshot.isStorage(carriedBlock()) && isAimingAtPart(player, false)) {
            if (!level().isClientSide && player instanceof ServerPlayer serverPlayer) openCarriedStorage(serverPlayer);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (carriedBlock().getBlock().getClass() == TrapDoorBlock.class && isAimingAtPart(player, false)) {
            if (!level().isClientSide && player instanceof ServerPlayer serverPlayer) toggleCarriedTrapdoor(serverPlayer);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (DoorSnapshot.isDoor(carriedBlock()) && isAimingAtPart(player, false)) {
            if (!level().isClientSide && player instanceof ServerPlayer serverPlayer) toggleCarriedDoor(serverPlayer);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (FurnaceSnapshot.isFurnace(carriedBlock()) && isAimingAtPart(player, false)) {
            if (!level().isClientSide && player instanceof ServerPlayer serverPlayer) openCarriedFurnace(serverPlayer);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return InteractionResult.PASS;
    }

    /** Change both the displayed door and its Rapier collision shape without resetting its pose. */
    public boolean toggleCarriedDoor(ServerPlayer player) {
        if (!(level() instanceof ServerLevel server) || !isAssembled() || isRemoved() || physicsFaulted
            || !DoorSnapshot.isDoor(carriedBlock()) || player.level() != server || !player.isAlive() || player.isSpectator()
            || player.distanceToSqr(this) > 64 || !server.mayInteract(player, blockPosition())) return false;
        DoorBlock door = (DoorBlock) carriedBlock().getBlock();
        if (!door.type().canOpenByHand()) return false;
        BlockState old = carriedBlock();
        try {
            initializePhysics();
            BlockState next = old.cycle(DoorBlock.OPEN);
            entityData.set(CARRIED_BLOCK, next);
            RapierNative.updateBodyShapes(physicsHandle, carriedCollisionBoxes());
            server.playSound(null, blockPosition(), next.getValue(DoorBlock.OPEN) ? door.type().doorOpen() : door.type().doorClose(),
                net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
            return true;
        } catch (Exception | LinkageError error) {
            entityData.set(CARRIED_BLOCK, old);
            LOGGER.error("Could not update moving door collision", error);
            stopPhysics();
            return false;
        }
    }

    public boolean toggleCarriedTrapdoor(ServerPlayer player) {
        if (!(level() instanceof ServerLevel server) || !isAssembled() || isRemoved() || physicsFaulted
            || carriedBlock().getBlock().getClass() != TrapDoorBlock.class || carriedBlock().is(Blocks.IRON_TRAPDOOR)
            || player.level() != server || !player.isAlive() || player.isSpectator()
            || player.distanceToSqr(this) > 64 || !server.mayInteract(player, blockPosition())) return false;
        BlockState old = carriedBlock();
        try {
            initializePhysics();
            BlockState next = old.cycle(TrapDoorBlock.OPEN);
            entityData.set(CARRIED_BLOCK, next);
            RapierNative.updateBodyShapes(physicsHandle, carriedCollisionBoxes());
            server.playSound(null, blockPosition(), next.getValue(TrapDoorBlock.OPEN)
                ? net.minecraft.sounds.SoundEvents.WOODEN_TRAPDOOR_OPEN : net.minecraft.sounds.SoundEvents.WOODEN_TRAPDOOR_CLOSE,
                net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
            return true;
        } catch (Exception | LinkageError error) {
            entityData.set(CARRIED_BLOCK, old);
            LOGGER.error("Could not update moving trapdoor collision", error);
            stopPhysics();
            return false;
        }
    }

    public void setFurnaceLit(boolean lit) {
        if (FurnaceSnapshot.isFurnace(carriedBlock())) entityData.set(CARRIED_BLOCK, carriedBlock().setValue(AbstractFurnaceBlock.LIT, lit));
    }

    private MovingFurnace getMovingFurnace() {
        if (movingFurnace == null) {
            if (!FurnaceSnapshot.isFurnace(carriedBlock()) || carriedBlockEntityData == null) throw new IllegalStateException("Missing furnace snapshot");
            MovingFurnace furnace = new MovingFurnace(this, blockPosition(), carriedBlock());
            furnace.load(carriedBlockEntityData.copy());
            furnace.start();
            movingFurnace = furnace;
        }
        return movingFurnace;
    }

    public boolean openCarriedFurnace(ServerPlayer player) {
        if (!(level() instanceof ServerLevel server) || !isAssembled() || isRemoved() || !FurnaceSnapshot.isFurnace(carriedBlock())
            || player.level() != server || !player.isAlive() || player.isSpectator() || player.distanceToSqr(this) > 64
            || !server.mayInteract(player, blockPosition())) return false;
        try {
            MovingFurnace furnace = getMovingFurnace();
            if (!furnace.canOpen(player)) return false;
            return player.openMenu(furnace).isPresent();
        } catch (Exception error) {
            LOGGER.error("Could not open moving furnace", error);
            return false;
        }
    }

    public boolean openCarriedCraftingTable(ServerPlayer player) {
        if (!(level() instanceof ServerLevel server) || !isAssembled() || isRemoved() || !carriedBlock().is(Blocks.CRAFTING_TABLE)
            || player.level() != server || !player.isAlive() || player.isSpectator() || player.distanceToSqr(this) > 64
            || !server.mayInteract(player, blockPosition())) return false;
        return player.openMenu(new SimpleMenuProvider((id, inv, p) -> {
            MovingCraftingMenu menu = new MovingCraftingMenu(id, inv, this);
            return menu.stillValid(p) ? menu : null;
        }, Component.translatable("container.crafting"))).isPresent();
    }

    /** Open a detached vanilla storage inventory. Automation is intentionally not simulated. */
    public boolean openCarriedStorage(ServerPlayer player) {
        if (!(level() instanceof ServerLevel server) || !isAssembled() || isRemoved()
            || !StorageSnapshot.isStorage(carriedBlock()) || carriedBlockEntityData == null
            || player.level() != server || !player.isAlive() || player.isSpectator() || player.distanceToSqr(this) > 64
            || !server.mayInteract(player, blockPosition())) return false;
        try {
            BlockEntity decoded = BlockEntity.loadStatic(blockPosition(), carriedBlock(), carriedBlockEntityData.copy());
            if (!StorageSnapshot.matches(carriedBlock(), decoded) || !(decoded instanceof RandomizableContainerBlockEntity container))
                throw new IllegalStateException("Invalid moving storage snapshot");
            container.setLevel(server);
            if (!container.canOpen(player)) return false;
            if (movingStorage == null) {
                container.unpackLootTable(player);
                carriedBlockEntityData = container.saveWithFullMetadata();
                movingStorage = new MovingStorageInventory(this, container);
            }
            MovingStorageInventory inventory = movingStorage;
            return player.openMenu(new SimpleMenuProvider((id, inv, p) -> {
                if (!inventory.stillValid(p)) return null;
                if (carriedBlock().is(Blocks.BARREL)) return ChestMenu.threeRows(id, inv, inventory);
                if (carriedBlock().is(Blocks.HOPPER)) return new HopperMenu(id, inv, inventory);
                return new DispenserMenu(id, inv, inventory);
            }, container.getDisplayName())).isPresent();
        } catch (Exception error) {
            LOGGER.error("Could not open moving storage; stored contents were preserved", error);
            player.displayClientMessage(Component.translatable("message.spacecraft.chest_open_failed"), true);
            return false;
        }
    }

    /** Opens a vanilla chest menu backed by private, server-side entity data. */
    public boolean openCarriedChest(ServerPlayer player) {
        if (!(level() instanceof ServerLevel server) || !isAssembled() || isRemoved()
                || !ChestSnapshot.isChest(carriedBlock()) || carriedBlockEntityData == null
                || player.level() != server || !player.isAlive() || player.isSpectator()
                || player.distanceToSqr(this) > 64.0 || !server.mayInteract(player, blockPosition())) return false;
        try {
            BlockEntity decoded = BlockEntity.loadStatic(blockPosition(), carriedBlock(), carriedBlockEntityData.copy());
            if (!(decoded instanceof ChestBlockEntity chest)) throw new IllegalStateException("Invalid chest snapshot");
            chest.setLevel(server);
            if (!chest.canOpen(player)) return false;
            ChestBlockEntity partner = null;
            if (hasDoubleChest()) {
                if (extraChestData == null) throw new IllegalStateException("Missing other chest half");
                BlockPos otherPos = blockPosition().relative(extraPartDirection());
                BlockEntity second = BlockEntity.loadStatic(otherPos, ChestSnapshot.partnerState(carriedBlock()), extraChestData.copy());
                if (!(second instanceof ChestBlockEntity other)) throw new IllegalStateException("Invalid other chest half");
                partner = other;
                partner.setLevel(server);
                if (!partner.canOpen(player)) return false;
            }
            if (movingChest == null) {
                chest.unpackLootTable(player);
                if (partner != null) partner.unpackLootTable(player);
                carriedBlockEntityData = chest.saveWithFullMetadata();
                if (partner != null) extraChestData = partner.saveWithFullMetadata();
                movingChest = new MovingChestInventory(this, chest, partner,
                    !hasDoubleChest() || carriedBlock().getValue(net.minecraft.world.level.block.ChestBlock.TYPE)
                        == net.minecraft.world.level.block.state.properties.ChestType.RIGHT);
            }
            MovingChestInventory inventory = movingChest;
            return player.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> !inventory.stillValid(p) ? null : hasDoubleChest()
                    ? ChestMenu.sixRows(id, inv, inventory) : ChestMenu.threeRows(id, inv, inventory),
                hasDoubleChest() ? Component.translatable("container.chestDouble") : chest.getDisplayName())).isPresent();
        } catch (Exception error) {
            LOGGER.error("Could not open moving chest; stored contents were preserved", error);
            player.displayClientMessage(Component.translatable("message.spacecraft.chest_open_failed"), true);
            return false;
        }
    }

    private void closeChestViewers() {
        if (!(level() instanceof ServerLevel server)) return;
        if (movingChest != null) movingChest.writeSnapshot();
        if (movingFurnace != null) movingFurnace.setChanged();
        if (movingStorage != null) movingStorage.writeSnapshot();
        for (ServerPlayer player : server.players()) {
            if (player.containerMenu instanceof MovingCraftingMenu menu && menu.belongsTo(this)
                    || player.containerMenu.slots.stream().anyMatch(slot -> (movingChest != null && slot.container == movingChest)
                    || (movingFurnace != null && slot.container == movingFurnace)
                    || (movingStorage != null && slot.container == movingStorage))) player.closeContainer();
        }
        if (movingChest != null) movingChest.writeSnapshot();
        if (movingFurnace != null) movingFurnace.setChanged();
        if (movingStorage != null) movingStorage.writeSnapshot();
    }

    /** Returns both original blocks only if two empty positions and player permissions are available. */
    public boolean tryRecover(Player player) {
        if (!isAssembled() || level().isClientSide || !(level() instanceof ServerLevel server)) return false;
        BlockPos target = BlockPos.containing(getX(), getY() + 0.5, getZ());
        BlockPos assembler = target.relative(assemblerFacing());
        BlockPos extra = hasExtraPart() ? target.relative(extraPartDirection()) : null;
        if (extra != null && (extra.equals(assembler) || !server.hasChunkAt(extra) || !server.mayInteract(player, extra)
                || !isEmptyRecoveryCell(server.getBlockState(extra))
                || !server.getEntities(this, new AABB(extra), e -> e.isAlive() && !e.isSpectator() && (!(e instanceof AssemblyCollisionPart part) || part.getParent() != this)).isEmpty())) {
            player.displayClientMessage(Component.translatable("message.spacecraft.recovery_blocked"), true);
            return false;
        }
        if (!server.hasChunkAt(target) || !server.hasChunkAt(assembler)
                || !server.mayInteract(player, target) || !server.mayInteract(player, assembler)
                || !isEmptyRecoveryCell(server.getBlockState(target)) || !isEmptyRecoveryCell(server.getBlockState(assembler))
                || !server.getEntities(this, new AABB(target), e -> e.isAlive() && !e.isSpectator() && (!(e instanceof AssemblyCollisionPart part) || part.getParent() != this)).isEmpty()
                || !server.getEntities(this, new AABB(assembler), e -> e.isAlive() && !e.isSpectator() && (!(e instanceof AssemblyCollisionPart part) || part.getParent() != this)).isEmpty()) {
            player.displayClientMessage(Component.translatable("message.spacecraft.recovery_blocked"), true);
            return false;
        }
        BlockState assemblerState = Spacecraft.PHYSICS_ASSEMBLER.get().defaultBlockState()
            .setValue(PhysicsAssemblerBlock.FACING, assemblerFacing()).setValue(PhysicsAssemblerBlock.LEVER_UP, false);
        BlockState carried = carriedBlock();
        boolean chest = ChestSnapshot.isChest(carried);
        boolean furnace = FurnaceSnapshot.isFurnace(carried);
        boolean storage = StorageSnapshot.isStorage(carried);
        boolean door = DoorSnapshot.isDoor(carried);
        if (carried.isAir() || (!chest && !furnace && !storage && carried.hasBlockEntity()) || !carried.getFluidState().isEmpty()
                || (chest && (carriedBlockEntityData == null || !ChestSnapshot.canPlace(server, target, carried)))
                || (hasDoubleChest() && extraChestData == null)
                || ((furnace || storage) && carriedBlockEntityData == null)
                || (door ? !DoorSnapshot.canPlace(server, target, carried) : !carried.canSurvive(server, target))) {
            player.displayClientMessage(Component.translatable("message.spacecraft.recovery_blocked"), true);
            return false;
        }
        closeChestViewers();
        releaseMovingLight();
        boolean placedBlock = false, placedExtra = false;
        BlockState extraState = extra == null ? null : extraPartState();
        try {
            placedBlock = server.setBlock(target, carried, extra == null ? 3 : 18);
            if (!placedBlock || !server.getBlockState(target).equals(carried)) {
                throw new IllegalStateException("Could not restore target block");
            }
            if (extra != null) {
                placedExtra = server.setBlock(extra, extraState, 18);
                if (!placedExtra || !server.getBlockState(extra).equals(extraState)) throw new IllegalStateException("Could not restore chest partner");
            }
            if (chest) ChestSnapshot.restoreData(server, target, carried, carriedBlockEntityData);
            if (hasDoubleChest()) ChestSnapshot.restoreData(server, extra, extraState, extraChestData);
            if (furnace) FurnaceSnapshot.restoreData(server, target, carried, carriedBlockEntityData);
            if (storage) StorageSnapshot.restoreData(server, target, carried, carriedBlockEntityData);
            if (!server.setBlock(assembler, assemblerState, 3)
                    || !server.getBlockState(target).equals(carried)
                    || (extra != null && !server.getBlockState(extra).equals(extraState))
                    || !server.getBlockState(assembler).equals(assemblerState)) {
                throw new IllegalStateException("Could not restore both blocks");
            }
            if (extra != null) { server.updateNeighborsAt(target, carried.getBlock()); server.updateNeighborsAt(extra, carried.getBlock()); }
            discard();
            player.displayClientMessage(Component.translatable("message.spacecraft.recovery_success"), true);
            return true;
        } catch (Exception error) {
            if (server.getBlockState(assembler).equals(assemblerState)) server.setBlock(assembler, Blocks.AIR.defaultBlockState(), 3);
            if (placedExtra && server.getBlockState(extra).equals(extraState)) {
                if (hasDoubleChest()) ChestSnapshot.detach(server, extra);
                server.setBlock(extra, Blocks.AIR.defaultBlockState(), 18);
            }
            if (placedBlock && server.getBlockState(target).equals(carried)) {
                if (chest || furnace || storage) ChestSnapshot.detach(server, target); // prevent dropping the restored inventory on rollback
                server.setBlock(target, Blocks.AIR.defaultBlockState(), extra == null ? 3 : 18);
            }
            LOGGER.error("Recovery failed; physics object remains", error);
            player.displayClientMessage(Component.translatable("message.spacecraft.recovery_blocked"), true);
            return false;
        }
    }

    private void stopPhysics() {
        physicsFaulted = true;
        if (physicsHandle != 0) {
            try { RapierNative.destroyBoxWorld(physicsHandle); }
            catch (Exception | LinkageError error) { LOGGER.error("Could not release physics box", error); }
            physicsHandle = 0;
        }
    }

    // /kill should not silently destroy blocks converted into a prototype physics object.
    @Override
    public void kill() { if (!isAssembled()) super.kill(); }

    @Override
    public AABB getBoundingBoxForCulling() { return isAssembled() ? getBoundingBox().inflate(1.5) : super.getBoundingBoxForCulling(); }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) { closeChestViewers(); releaseMovingLight(); }
        if (!level().isClientSide && physicsHandle != 0) {
            try { RapierNative.destroyBoxWorld(physicsHandle); }
            catch (Exception | LinkageError error) { LOGGER.error("Could not release physics box", error); }
            physicsHandle = 0;
        }
        super.remove(reason);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(ASSEMBLED, tag.getBoolean("SpacecraftAssembled"));
        // Assemblies from versions before 1.0.11 always carried stone.
        if (tag.contains("SpacecraftBlockEntity", 10)) carriedBlockEntityData = tag.getCompound("SpacecraftBlockEntity").copy();
        if (tag.contains("SpacecraftExtraChest", 10)) extraChestData = tag.getCompound("SpacecraftExtraChest").copy();
        if (tag.contains("SpacecraftCarriedBlock", 10)) {
            entityData.set(CARRIED_BLOCK, NbtUtils.readBlockState(level().holderLookup(Registries.BLOCK), tag.getCompound("SpacecraftCarriedBlock")));
        }
        physicsFaulted = tag.getBoolean("SpacecraftPhysicsFaulted");
        entityData.set(ASSEMBLER_FACING, Direction.from3DDataValue(tag.getInt("SpacecraftFacing")).get3DDataValue());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (!level().isClientSide && movingChest != null) movingChest.writeSnapshot();
        if (!level().isClientSide && movingFurnace != null) movingFurnace.setChanged();
        if (!level().isClientSide && movingStorage != null) movingStorage.writeSnapshot();
        tag.putBoolean("SpacecraftAssembled", isAssembled());
        tag.put("SpacecraftCarriedBlock", NbtUtils.writeBlockState(carriedBlock()));
        if (carriedBlockEntityData != null) tag.put("SpacecraftBlockEntity", carriedBlockEntityData.copy());
        if (extraChestData != null) tag.put("SpacecraftExtraChest", extraChestData.copy());
        tag.putBoolean("SpacecraftPhysicsFaulted", physicsFaulted);
        tag.putInt("SpacecraftFacing", assemblerFacing().get3DDataValue());
    }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
