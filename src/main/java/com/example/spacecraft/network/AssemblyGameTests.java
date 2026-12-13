package com.example.spacecraft.network;

import com.example.spacecraft.Spacecraft;
import com.example.spacecraft.block.ChestSnapshot;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import com.example.spacecraft.entity.PhysicsBoxEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("spacecraft")
@PrefixGameTestTemplate(false)
public class AssemblyGameTests {
    private static void refreshCollision(PhysicsBoxEntity box, boolean carry) {
        try {
            var method = PhysicsBoxEntity.class.getDeclaredMethod("updateCollisionParts", boolean.class);
            method.setAccessible(true);
            method.invoke(box, carry);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void assemblyPlayerCollision(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 3, 2));
        var box = Spacecraft.PHYSICS_BOX.get().create(level);
        if (box == null) throw new AssertionError("Box creation failed");
        box.moveTo(pos.getX()+0.5, pos.getY(), pos.getZ()+0.5, 0, 0);
        box.configureAssembly(net.minecraft.core.Direction.EAST, pos, pos.east(), Blocks.STONE_SLAB.defaultBlockState());
        level.addFreshEntity(box);
        refreshCollision(box, false);
        var stand = net.minecraft.world.entity.EntityType.ARMOR_STAND.create(level);
        if (stand == null) throw new AssertionError("Rider creation failed");
        stand.setNoGravity(true);
        stand.moveTo(pos.getX()+0.5, pos.getY()+2.0, pos.getZ()+0.5, 0, 0);
        level.addFreshEntity(stand);
        stand.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(0, -2, 0));
        if (Math.abs(stand.getY() - (pos.getY()+0.5-1.0/32.0)) > 1e-5) throw new AssertionError("Rider did not land on slab: " + stand.getY());
        if (!stand.onGround()) throw new AssertionError("Landing did not set onGround");
        refreshCollision(box, true);
        if (!stand.onGround()) throw new AssertionError("Stationary platform cleared onGround");
        double x = stand.getX();
        box.setPos(box.getX() + 0.25, box.getY(), box.getZ());
        refreshCollision(box, true);
        if (Math.abs(stand.getX() - x - 0.25) > 1e-5) throw new AssertionError("Rider was not carried");
        if (!stand.onGround()) throw new AssertionError("Moving platform cleared onGround");
        double y = stand.getY();
        box.setPos(box.getX(), box.getY() + 0.125, box.getZ());
        refreshCollision(box, true);
        if (Math.abs(stand.getY() - y - 0.125) > 1e-5 || !stand.onGround())
            throw new AssertionError("Rider did not follow rising platform");
        box.setPos(box.getX(), box.getY() - 0.125, box.getZ());
        refreshCollision(box, true);
        if (Math.abs(stand.getY() - y) > 1e-5 || !stand.onGround())
            throw new AssertionError("Rider did not follow descending platform");
        level.setBlock(pos.east().above(), Blocks.STONE.defaultBlockState(), 3);
        x = stand.getX();
        box.setPos(box.getX() + 0.2, box.getY(), box.getZ());
        refreshCollision(box, true);
        if (stand.getX() > x + 1e-5) throw new AssertionError("Rider moved through wall");
        level.removeBlock(pos.east().above(), false);
        stand.discard();
        var player = FakePlayerFactory.getMinecraft(level);
        player.moveTo(box.getX(), pos.getY()+2, box.getZ(), 0, 0);
        player.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(0, -2, 0));
        if (Math.abs(player.getY() - (pos.getY()+0.5-1.0/32.0)) > 1e-5) throw new AssertionError("Player did not land on slab");
        float stepHeight = player.maxUpStep();
        player.setMaxUpStep(0);
        player.moveTo(box.getX()-1.5, pos.getY()+0.1, box.getZ(), 0, 0);
        player.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(2, 0, 0));
        if (player.getX() > box.getX()-0.5) throw new AssertionError("Player walked through side: " + player.getX());
        player.setMaxUpStep(stepHeight);
        player.moveTo(pos.getX()+4, pos.getY(), pos.getZ()+4, 0, 0);
        if (!box.tryRecover(player) || !level.getBlockState(pos).is(Blocks.STONE_SLAB))
            throw new AssertionError("Recovery blocked by own collision parts");
        System.out.println("SPACECRAFT_RIDER_COLLISION_PASSED");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void walkingDoesNotTriggerPositionCorrection(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 3, 2));
        var box = Spacecraft.PHYSICS_BOX.get().create(level);
        if (box == null) throw new AssertionError("Box creation failed");
        // Server is 0.002 blocks ahead of the client's last received position.
        box.moveTo(pos.getX()+0.5, pos.getY()+0.002, pos.getZ()+0.5, 0, 0);
        box.configureAssembly(net.minecraft.core.Direction.EAST, pos, pos.east(), Blocks.STONE_SLAB.defaultBlockState());
        level.addFreshEntity(box);
        refreshCollision(box, false);
        var player = FakePlayerFactory.getMinecraft(level);
        double y = pos.getY()+0.5, z = pos.getZ()+0.5;
        player.moveTo(pos.getX()-0.4, y, z, 0, 0);
        var old = player.getBoundingBox();
        var listener = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),
            new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), player);
        try {
            var check = net.minecraft.server.network.ServerGamePacketListenerImpl.class.getDeclaredMethod(
                "isPlayerCollidingWithAnythingNew", net.minecraft.world.level.LevelReader.class, AABB.class,
                double.class, double.class, double.class);
            check.setAccessible(true);
            boolean rejected = (boolean) check.invoke(listener, level, old, pos.getX()+0.3, y, z);
            if (rejected) throw new AssertionError("Walking onto a slightly desynchronized platform would be rolled back");
            // The safety margin must not disable ordinary block collision validation.
            level.setBlock(pos.west().above(), Blocks.STONE.defaultBlockState(), 3);
            player.moveTo(pos.getX()-1.5, y, z, 0, 0);
            old = player.getBoundingBox();
            rejected = (boolean) check.invoke(listener, level, old, pos.getX()-0.7, y, z);
            if (!rejected) throw new AssertionError("Wall collision would not be validated");
            level.removeBlock(pos.west().above(), false);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        box.discard();
        System.out.println("SPACECRAFT_WALK_CORRECTION_PASSED");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void relativeRiderMovement(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 3, 2));
        var box = Spacecraft.PHYSICS_BOX.get().create(level);
        if (box == null) throw new AssertionError("Box creation failed");
        box.moveTo(pos.getX()+0.5, pos.getY(), pos.getZ()+0.5, 0, 0);
        box.configureAssembly(net.minecraft.core.Direction.EAST, pos, pos.east(), Blocks.STONE_SLAB.defaultBlockState());
        level.addFreshEntity(box);
        refreshCollision(box, false);
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(
            java.util.UUID.fromString("86d9845a-5f25-4e4c-9c72-ad24303d8e12"), "RelativeRider"));
        player.moveTo(pos.getX()+0.4, pos.getY()+0.5, pos.getZ()+0.5, 0, 0);
        var local = box.toLocalPosition(player.position().add(0.2, 0, 0));
        var oldConnection = player.connection;
        class Receiver extends net.minecraft.server.network.ServerGamePacketListenerImpl {
            net.minecraft.network.protocol.game.ServerboundMovePlayerPacket received;
            boolean suppressed;
            Receiver(net.minecraft.server.level.ServerPlayer target) { super(level.getServer(), new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), target); }
            @Override public void handleMovePlayer(net.minecraft.network.protocol.game.ServerboundMovePlayerPacket packet) {
                received = packet;
                suppressed = !box.getParts()[0].canBeCollidedWith();
            }
        }
        var receiver = new Receiver(player);
        player.connection = receiver;
        try {
            // The body moved between the client pose and server handling.
            box.setPos(box.getX()+0.2, box.getY(), box.getZ());
            refreshCollision(box, false);
            if (!box.handleRiderMovement(player, local, 0, 0, 35, 10) || receiver.received == null || !receiver.suppressed)
                throw new AssertionError("Relative movement not handed to vanilla validation");
            if (Math.abs(receiver.received.getX(0) - (pos.getX()+0.8)) > 1e-5
                    || Math.abs(receiver.received.getY(0) - (pos.getY()+0.5)) > 1e-5)
                throw new AssertionError("Incorrect transformed rider position");
            if (!box.getParts()[0].canBeCollidedWith()) throw new AssertionError("Collision suppression was not restored");
            receiver.received = null;
            if (box.handleRiderMovement(player, new net.minecraft.world.phys.Vec3(Double.NaN, 0, 0), 0, 0, 0, 0)
                || box.handleRiderMovement(player, new net.minecraft.world.phys.Vec3(100, 0, 0), 0, 0, 0, 0)
                || box.handleRiderMovement(player, local.add(0, 1, 0), 0, 0, 0, 0) || receiver.received != null)
                throw new AssertionError("Invalid or airborne rider movement was accepted");
            player.moveTo(pos.getX()+4, pos.getY()+0.5, pos.getZ()+0.5, 0, 0);
            if (box.handleRiderMovement(player, local, 0, 0, 0, 0)) throw new AssertionError("Distant player accepted");
        } finally { player.connection = oldConnection; box.discard(); }
        System.out.println("SPACECRAFT_RELATIVE_RIDER_PASSED");
        h.succeed();
    }

    @SuppressWarnings("unchecked")
    private static void setRoll(PhysicsBoxEntity box, double degrees) {
        try {
            var z = PhysicsBoxEntity.class.getDeclaredField("QZ");
            var w = PhysicsBoxEntity.class.getDeclaredField("QW");
            z.setAccessible(true); w.setAccessible(true);
            box.getEntityData().set((net.minecraft.network.syncher.EntityDataAccessor<Float>) z.get(null), (float) Math.sin(Math.toRadians(degrees) / 2));
            box.getEntityData().set((net.minecraft.network.syncher.EntityDataAccessor<Float>) w.get(null), (float) Math.cos(Math.toRadians(degrees) / 2));
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void riderOnTippingBlock(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 3, 2));
        var box = Spacecraft.PHYSICS_BOX.get().create(level);
        if (box == null) throw new AssertionError("Box creation failed");
        box.moveTo(pos.getX()+0.5, pos.getY(), pos.getZ()+0.5, 0, 0);
        level.addFreshEntity(box);
        refreshCollision(box, false);
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(
            java.util.UUID.fromString("79925595-823b-4d0e-a506-92da89a0f1f4"), "TippingRider"));
        player.moveTo(pos.getX()+0.5, pos.getY()+1.0, pos.getZ()+0.5, 0, 0);
        var oldConnection = player.connection;
        class Receiver extends net.minecraft.server.network.ServerGamePacketListenerImpl {
            net.minecraft.network.protocol.game.ServerboundMovePlayerPacket received;
            Receiver(net.minecraft.server.level.ServerPlayer target) { super(level.getServer(), new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), target); }
            @Override public void handleMovePlayer(net.minecraft.network.protocol.game.ServerboundMovePlayerPacket packet) {
                received = packet;
                player.setPos(packet.getX(player.getX()), packet.getY(player.getY()), packet.getZ(player.getZ()));
            }
        }
        var receiver = new Receiver(player);
        player.connection = receiver;
        try {
            var oldLocal = box.toLocalPosition(player.position());
            int support = box.riderSupportIndex(player.getBoundingBox(), 0.08);
            if (support != 0) throw new AssertionError("Initial support missing");
            setRoll(box, 45);
            if (box.toLocalPosition(player.position()).distanceToSqr(oldLocal) > 1e-10)
                throw new AssertionError("Incoming rotation changed collision snapshot too early");
            refreshCollision(box, false);
            // Demonstrate the old failure: a rigidly rotated point misses the enclosing AABB top.
            var raw = box.fromLocalPosition(oldLocal);
            if (Math.abs(raw.y - box.riderSupportHeight(support)) < 0.15)
                throw new AssertionError("Test did not reproduce the rotated-surface discrepancy");
            if (!box.handleRiderMovement(player, oldLocal, support, 0, 0, 0) || receiver.received == null)
                throw new AssertionError("Rider rejected while block tips to 45 degrees");
            if (Math.abs(player.getY() - box.riderSupportHeight(support)) > 1e-5)
                throw new AssertionError("Rider not aligned with rotating AABB top");
            var nextLocal = box.toLocalPosition(player.position());
            setRoll(box, 90);
            refreshCollision(box, false);
            receiver.received = null;
            if (!box.handleRiderMovement(player, nextLocal, support, 0, 0, 0) || receiver.received == null)
                throw new AssertionError("Rider rejected as block finishes tipping");
            if (Math.abs(player.getY() - box.riderSupportHeight(support)) > 1e-5)
                throw new AssertionError("Rider not aligned after tipping");
            receiver.received = null;
            if (box.handleRiderMovement(player, nextLocal, -1, 0, 0, 0)
                    || box.handleRiderMovement(player, nextLocal, 999, 0, 0, 0)
                    || box.handleRiderMovement(player, nextLocal, support, Double.NaN, 0, 0)
                    || box.handleRiderMovement(player, nextLocal, support, 0.5, 0, 0)
                    || receiver.received != null) throw new AssertionError("Invalid support data accepted");
        } finally { player.connection = oldConnection; box.discard(); }
        System.out.println("SPACECRAFT_TIPPING_RIDER_PASSED");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void tippingRiderVanillaValidation(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 3, 2));
        var box = Spacecraft.PHYSICS_BOX.get().create(level);
        if (box == null) throw new AssertionError("Box creation failed");
        box.moveTo(pos.getX()+0.5, pos.getY(), pos.getZ()+0.5, 0, 0);
        level.addFreshEntity(box);
        refreshCollision(box, false);
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(
            java.util.UUID.fromString("99de84e3-1851-4f37-b538-e1f3f7ea0a87"), "ValidatedRider"));
        player.moveTo(pos.getX()+0.5, pos.getY()+1.0, pos.getZ()+0.5, 0, 0);
        player.setLastSectionPos(net.minecraft.core.SectionPos.of(player));
        var oldConnection = player.connection;
        class Receiver extends net.minecraft.server.network.ServerGamePacketListenerImpl {
            int corrections;
            Receiver(net.minecraft.server.level.ServerPlayer target) { super(level.getServer(), new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), target); }
            @Override public void teleport(double x, double y, double z, float yaw, float pitch) { corrections++; }
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) { }
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet, net.minecraft.network.PacketSendListener listener) { }
        }
        var receiver = new Receiver(player);
        player.connection = receiver;
        try {
            receiver.resetPosition();
            var oldLocal = box.toLocalPosition(player.position());
            setRoll(box, 45);
            refreshCollision(box, false);
            if (!box.handleRiderMovement(player, oldLocal, 0, 0, 0, 0) || receiver.corrections != 0)
                throw new AssertionError("Vanilla movement validation corrected a tipping rider");
            if (Math.abs(player.getY() - box.riderSupportHeight(0)) > 1e-5)
                throw new AssertionError("Vanilla movement handler did not accept the tipped pose");
            // A real wall must still be enforced by the vanilla handler, even while on the body.
            setRoll(box, 0);
            refreshCollision(box, false);
            player.moveTo(pos.getX()+0.5, pos.getY()+1.0, pos.getZ()+0.5, 0, 0);
            player.setLastSectionPos(net.minecraft.core.SectionPos.of(player));
            receiver.resetPosition();
            level.setBlock(pos.west().above(), Blocks.STONE.defaultBlockState(), 3);
            var intoWall = box.toLocalPosition(player.position().add(-0.3, 0, 0));
            if (!box.handleRiderMovement(player, intoWall, 0, 0, 0, 0) || receiver.corrections == 0)
                throw new AssertionError("Vanilla movement validation failed to reject a wall crossing");
            level.removeBlock(pos.west().above(), false);
        } finally { player.connection = oldConnection; box.discard(); }
        System.out.println("SPACECRAFT_TIPPING_VANILLA_VALIDATION_PASSED");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void chestRoundTrip(GameTestHelper h) { chestRoundTrip(h, false); }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void trappedChestRoundTrip(GameTestHelper h) { chestRoundTrip(h, true); }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingTrapdoor(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(pos, Blocks.OAK_TRAPDOOR.defaultBlockState(), 3);
        level.setBlock(pos.above(), Spacecraft.PHYSICS_ASSEMBLER.get().defaultBlockState(), 3);
        var player = FakePlayerFactory.getMinecraft(level);
        player.moveTo(pos.getX() + 4, pos.getY(), pos.getZ() + 4, 0, 0);
        AssemblerNetwork.assemble(player, pos.above(), level.getBlockState(pos.above()));
        var entities = level.getEntitiesOfClass(PhysicsBoxEntity.class, new AABB(pos).inflate(2));
        if (entities.size() != 1 || !level.getBlockState(pos).isAir()) throw new AssertionError("Trapdoor not assembled");
        var box = entities.get(0);
        if (!box.toggleCarriedTrapdoor(player) || !box.carriedBlock().getValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN))
            throw new AssertionError("Trapdoor did not open");
        if (!box.toggleCarriedTrapdoor(player) || box.carriedBlock().getValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN))
            throw new AssertionError("Trapdoor did not close");
        if (!box.toggleCarriedTrapdoor(player)) throw new AssertionError("Trapdoor did not reopen");
        var saved = box.saveWithoutId(new CompoundTag());
        box.discard();
        var loaded = Spacecraft.PHYSICS_BOX.get().create(level);
        if (loaded == null) throw new AssertionError("Could not reload trapdoor");
        loaded.load(saved);
        if (!loaded.tryRecover(player) || !level.getBlockState(pos).is(Blocks.OAK_TRAPDOOR)
            || !level.getBlockState(pos).getValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN))
            throw new AssertionError("Open trapdoor not recovered");
        System.out.println("SPACECRAFT_MOVING_TRAPDOOR_PASSED");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingCraftingTable(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(pos, Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
        level.setBlock(pos.above(), Spacecraft.PHYSICS_ASSEMBLER.get().defaultBlockState(), 3);
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(
            java.util.UUID.fromString("2d622f29-6c3f-46a4-8aaa-9ab24ed66137"), "CraftingViewer"));
        player.moveTo(pos.getX() + 4, pos.getY(), pos.getZ() + 4, 0, 0);
        AssemblerNetwork.assemble(player, pos.above(), level.getBlockState(pos.above()));
        var entities = level.getEntitiesOfClass(PhysicsBoxEntity.class, new AABB(pos).inflate(2));
        if (entities.size() != 1 || !level.getBlockState(pos).isAir()) throw new AssertionError("Crafting table not assembled");
        var box = entities.get(0);
        player.moveTo(pos.getX() + 0.5, pos.getY() - 1, pos.getZ() + 4.0, 180, 0);
        box.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        if (!(player.containerMenu instanceof com.example.spacecraft.entity.MovingCraftingMenu menu)) throw new AssertionError("Moving crafting menu missing");
        menu.getSlot(1).set(new ItemStack(Items.OAK_LOG));
        if (!menu.getSlot(0).getItem().is(Items.OAK_PLANKS) || menu.getSlot(0).getItem().getCount() != 4)
            throw new AssertionError("Crafting recipe was not evaluated");
        var result = menu.getSlot(0).safeTake(4, 64, player);
        if (!result.is(Items.OAK_PLANKS) || result.getCount() != 4 || !menu.getSlot(1).getItem().isEmpty())
            throw new AssertionError("Crafting result or ingredients incorrect");
        menu.getSlot(2).set(new ItemStack(Items.DIAMOND, 3));
        player.closeContainer();
        int diamonds = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (stack.is(Items.DIAMOND)) diamonds += stack.getCount();
        }
        if (diamonds != 3) throw new AssertionError("Uncrafted items not returned on close");
        if (!box.tryRecover(player) || !level.getBlockState(pos).is(Blocks.CRAFTING_TABLE)) throw new AssertionError("Crafting table not recovered");
        System.out.println("SPACECRAFT_MOVING_CRAFTING_PASSED");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingBarrel(GameTestHelper h) { movingStorage(h, Blocks.BARREL, 27); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingDispenser(GameTestHelper h) { movingStorage(h, Blocks.DISPENSER, 9); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingDropper(GameTestHelper h) { movingStorage(h, Blocks.DROPPER, 9); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingHopper(GameTestHelper h) { movingStorage(h, Blocks.HOPPER, 5); }

    private static void movingStorage(GameTestHelper h, net.minecraft.world.level.block.Block block, int size) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(pos, block.defaultBlockState(), 3);
        level.setBlock(pos.above(), Spacecraft.PHYSICS_ASSEMBLER.get().defaultBlockState(), 3);
        var originalInventory = (net.minecraft.world.Container) level.getBlockEntity(pos);
        originalInventory.setItem(0, new ItemStack(Items.DIAMOND, 7));
        originalInventory.setItem(size - 1, new ItemStack(Items.APPLE, 11));
        var player = FakePlayerFactory.getMinecraft(level);
        player.moveTo(pos.getX() + 4, pos.getY(), pos.getZ() + 4, 0, 0);
        AssemblerNetwork.assemble(player, pos.above(), level.getBlockState(pos.above()));
        if (!level.getBlockState(pos).isAir()) throw new AssertionError("Storage not assembled: " + block);
        var entities = level.getEntitiesOfClass(PhysicsBoxEntity.class, new AABB(pos).inflate(2));
        if (entities.size() != 1) throw new AssertionError("Expected one storage assembly");
        var box = entities.get(0);
        if (!box.openCarriedStorage(player) || player.containerMenu.slots.size() != size + 36) throw new AssertionError("Wrong storage menu");
        if (!player.containerMenu.getSlot(0).getItem().is(Items.DIAMOND)) throw new AssertionError("Missing original inventory");
        player.containerMenu.getSlot(0).set(new ItemStack(Items.GOLD_INGOT, 5));
        player.containerMenu.getSlot(size - 1).set(new ItemStack(Items.NETHER_STAR, 3));
        var saved = box.saveWithoutId(new CompoundTag());
        player.closeContainer();
        box.discard();
        var loaded = Spacecraft.PHYSICS_BOX.get().create(level);
        if (loaded == null) throw new AssertionError("Could not reload storage assembly");
        loaded.load(saved);
        level.setBlock(pos.above(), Blocks.STONE.defaultBlockState(), 3);
        if (loaded.tryRecover(player) || loaded.carriedBlockEntityData() == null) throw new AssertionError("Blocked recovery lost storage");
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 3);
        if (!loaded.tryRecover(player)) throw new AssertionError("Storage recovery failed");
        if (!level.getBlockState(pos).is(block)) throw new AssertionError("Wrong restored storage block");
        var restored = (net.minecraft.world.Container) level.getBlockEntity(pos);
        if (!restored.getItem(0).is(Items.GOLD_INGOT) || restored.getItem(0).getCount() != 5
            || !restored.getItem(size - 1).is(Items.NETHER_STAR) || restored.getItem(size - 1).getCount() != 3)
            throw new AssertionError("Storage contents differ after recovery");
        if (!level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).isEmpty()) throw new AssertionError("Storage dropped items");
        System.out.println("SPACECRAFT_MOVING_STORAGE_PASSED");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingSand(GameTestHelper h) { fallingBlockRoundTrip(h, Blocks.SAND); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingRedSand(GameTestHelper h) { fallingBlockRoundTrip(h, Blocks.RED_SAND); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingGravel(GameTestHelper h) { fallingBlockRoundTrip(h, Blocks.GRAVEL); }

    private static void fallingBlockRoundTrip(GameTestHelper h, net.minecraft.world.level.block.Block block) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(pos, block.defaultBlockState(), 3);
        level.setBlock(pos.above(), Spacecraft.PHYSICS_ASSEMBLER.get().defaultBlockState(), 3);
        var player = FakePlayerFactory.getMinecraft(level);
        player.moveTo(pos.getX() + 4, pos.getY(), pos.getZ() + 4, 0, 0);
        AssemblerNetwork.assemble(player, pos.above(), level.getBlockState(pos.above()));
        var entities = level.getEntitiesOfClass(PhysicsBoxEntity.class, new AABB(pos).inflate(2));
        if (entities.size() != 1 || !level.getBlockState(pos).isAir()) throw new AssertionError("Falling block not assembled: " + block);
        var box = entities.get(0);
        var saved = box.saveWithoutId(new CompoundTag());
        box.discard();
        var loaded = Spacecraft.PHYSICS_BOX.get().create(level);
        if (loaded == null) throw new AssertionError("Could not reload assembly");
        loaded.load(saved);
        if (!loaded.tryRecover(player) || !level.getBlockState(pos).is(block)) throw new AssertionError("Falling block not recovered");
        level.removeBlock(pos.below(), false);
        h.runAfterDelay(5, () -> {
            if (level.getBlockState(pos).is(block)) { h.fail("Recovered falling block did not resume falling"); return; }
            System.out.println("SPACECRAFT_FALLING_BLOCK_PASSED");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingDoorLower(GameTestHelper h) { movingDoor(h, false); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingDoorUpper(GameTestHelper h) { movingDoor(h, true); }

    private static void movingDoor(GameTestHelper h, boolean upper) {
        var level = h.getLevel();
        var lower = h.absolutePos(new BlockPos(2, 2, 2));
        var target = upper ? lower.above() : lower;
        var assembler = target.east();
        var state = Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.FACING, net.minecraft.core.Direction.NORTH);
        var top = state.setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
        level.setBlock(lower.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(lower, state, 18);
        level.setBlock(lower.above(), top, 18);
        level.setBlock(assembler, Spacecraft.PHYSICS_ASSEMBLER.get().defaultBlockState()
            .setValue(com.example.spacecraft.block.PhysicsAssemblerBlock.FACING, net.minecraft.core.Direction.EAST), 3);
        var player = FakePlayerFactory.getMinecraft(level);
        player.moveTo(lower.getX() + 4, lower.getY(), lower.getZ() + 4, 0, 0);
        AssemblerNetwork.assemble(player, assembler, level.getBlockState(assembler));
        if (!level.getBlockState(lower).isAir() || !level.getBlockState(lower.above()).isAir()) throw new AssertionError("Door was not assembled");
        var entities = level.getEntitiesOfClass(PhysicsBoxEntity.class, new AABB(lower).inflate(2));
        if (entities.size() != 1) throw new AssertionError("Door assembly missing");
        var box = entities.get(0);
        // Exercise the same aiming/interaction path used by real players, not only the toggle helper.
        player.moveTo(target.getX() + 0.5, target.getY() - 1, target.getZ() + 4.0, 180, 0);
        box.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        if (!box.carriedBlock().getValue(net.minecraft.world.level.block.DoorBlock.OPEN))
            throw new AssertionError("Aimed door interaction did not open");
        if (!box.toggleCarriedDoor(player) || box.carriedBlock().getValue(net.minecraft.world.level.block.DoorBlock.OPEN))
            throw new AssertionError("Door did not close");
        if (!box.toggleCarriedDoor(player)) throw new AssertionError("Door did not reopen");
        var saved = box.saveWithoutId(new CompoundTag());
        box.discard();
        var loaded = Spacecraft.PHYSICS_BOX.get().create(level);
        if (loaded == null) throw new AssertionError("Could not reload door");
        loaded.load(saved);
        if (!loaded.tryRecover(player)) throw new AssertionError("Door did not recover");
        var bottom = level.getBlockState(lower); var above = level.getBlockState(lower.above());
        if (!bottom.is(Blocks.OAK_DOOR) || !above.is(Blocks.OAK_DOOR)
            || !bottom.getValue(net.minecraft.world.level.block.DoorBlock.OPEN) || !above.getValue(net.minecraft.world.level.block.DoorBlock.OPEN))
            throw new AssertionError("Door state was not restored");
        System.out.println("SPACECRAFT_MOVING_DOOR_PASSED");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingLight(GameTestHelper h) { movingLight(h, Blocks.GLOWSTONE); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingTorchLight(GameTestHelper h) { movingLight(h, Blocks.TORCH); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void movingLanternLight(GameTestHelper h) { movingLight(h, Blocks.LANTERN); }

    private static void movingLight(GameTestHelper h, net.minecraft.world.level.block.Block source) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        h.setBlock(2, 1, 2, Blocks.STONE);
        level.setBlock(pos, source.defaultBlockState(), 3);
        level.setBlock(pos.above(), Spacecraft.PHYSICS_ASSEMBLER.get().defaultBlockState(), 3);
        var player = FakePlayerFactory.getMinecraft(level);
        player.moveTo(pos.getX() + 4, pos.getY(), pos.getZ() + 4, 0, 0);
        AssemblerNetwork.assemble(player, pos.above(), level.getBlockState(pos.above()));
        var entities = level.getEntitiesOfClass(PhysicsBoxEntity.class, new AABB(pos).inflate(2));
        if (entities.size() != 1) throw new AssertionError("Glowstone assembly failed");
        var box = entities.get(0);
        h.runAfterDelay(30, () -> {
            try {
                var lightPos = BlockPos.containing(box.getX(), box.getY() + 0.5, box.getZ());
                if (!level.getBlockState(lightPos).is(Spacecraft.MOVING_LIGHT.get())) throw new AssertionError("Moving light proxy missing");
                if (level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, lightPos.east()) < 10)
                    throw new AssertionError("Moving glowstone did not illuminate its surroundings");
                var proxy = (com.example.spacecraft.block.MovingLightBlockEntity) level.getBlockEntity(lightPos);
                var other = java.util.UUID.fromString("b4ca6d3e-6f77-4b5b-bddb-a53e1242ce03");
                proxy.renew(other, 7, level.getGameTime());
                box.discard();
                if (!level.getBlockState(lightPos).is(Spacecraft.MOVING_LIGHT.get())
                    || level.getBlockState(lightPos).getValue(com.example.spacecraft.block.MovingLightBlock.LIGHT) != 7)
                    throw new AssertionError("Shared light lease was not preserved");
                proxy.release(other);
                if (!level.getBlockState(lightPos).isAir()) throw new AssertionError("Light proxy left behind after removal");
                System.out.println("SPACECRAFT_MOVING_LIGHT_PASSED");
                h.succeed();
            } catch (Throwable error) { h.fail(error.toString()); }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void doubleChestRight(GameTestHelper h) { doubleChestRoundTrip(h, false, ChestType.RIGHT); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void doubleChestLeft(GameTestHelper h) { doubleChestRoundTrip(h, false, ChestType.LEFT); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void doubleTrappedRight(GameTestHelper h) { doubleChestRoundTrip(h, true, ChestType.RIGHT); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void doubleTrappedLeft(GameTestHelper h) { doubleChestRoundTrip(h, true, ChestType.LEFT); }

    private static void doubleChestRoundTrip(GameTestHelper h, boolean trapped, ChestType type) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        var assembler = pos.above();
        var state = (trapped ? Blocks.TRAPPED_CHEST : Blocks.CHEST).defaultBlockState()
            .setValue(ChestBlock.FACING, net.minecraft.core.Direction.NORTH).setValue(ChestBlock.TYPE, type);
        var otherPos = ChestSnapshot.partnerPos(pos, state);
        var otherState = ChestSnapshot.partnerState(state);
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(otherPos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(pos, state, 18);
        level.setBlock(otherPos, otherState, 18);
        level.setBlock(assembler, Spacecraft.PHYSICS_ASSEMBLER.get().defaultBlockState(), 3);
        var chest = (ChestBlockEntity) level.getBlockEntity(pos);
        var other = (ChestBlockEntity) level.getBlockEntity(otherPos);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 7));
        other.setItem(0, new ItemStack(Items.EMERALD, 9));
        var player = FakePlayerFactory.getMinecraft(level);
        player.moveTo(pos.getX() + 4, pos.getY(), pos.getZ() + 4, 0, 0);
        AssemblerNetwork.assemble(player, assembler, level.getBlockState(assembler));
        if (!level.getBlockState(pos).isAir() || !level.getBlockState(otherPos).isAir()) throw new AssertionError("Double chest not assembled");
        var entities = level.getEntitiesOfClass(PhysicsBoxEntity.class, new AABB(pos).inflate(2));
        if (entities.size() != 1) throw new AssertionError("Expected one double chest entity");
        var original = entities.get(0);
        player.moveTo(otherPos.getX() + 0.5, otherPos.getY() - 1, otherPos.getZ() + 4.0, 180, 0);
        original.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        if (player.containerMenu.slots.size() != 90) throw new AssertionError("Aiming at the other chest half did not open the menu");
        var first = player.containerMenu.getSlot(0).getItem();
        var second = player.containerMenu.getSlot(27).getItem();
        if (!(first.is(Items.DIAMOND) && second.is(Items.EMERALD) || first.is(Items.EMERALD) && second.is(Items.DIAMOND)))
            throw new AssertionError("Double chest contents are missing");
        player.containerMenu.getSlot(0).set(new ItemStack(Items.GOLD_INGOT, 5));
        player.containerMenu.getSlot(27).set(new ItemStack(Items.NETHER_STAR, 3));
        var saved = original.saveWithoutId(new CompoundTag());
        player.closeContainer();
        original.discard();
        var loaded = Spacecraft.PHYSICS_BOX.get().create(level);
        if (loaded == null) throw new AssertionError("Could not reload double chest");
        loaded.load(saved);
        level.setBlock(otherPos, Blocks.STONE.defaultBlockState(), 3);
        if (loaded.tryRecover(player) || loaded.extraChestData() == null) throw new AssertionError("Blocked restore lost other half");
        level.setBlock(otherPos, Blocks.AIR.defaultBlockState(), 3);
        if (!loaded.tryRecover(player)) throw new AssertionError("Double chest restore failed");
        if (!level.getBlockState(pos).equals(state) || !level.getBlockState(otherPos).equals(otherState)) throw new AssertionError("Chest states changed");
        var restored = (ChestBlockEntity) level.getBlockEntity(pos);
        var restoredOther = (ChestBlockEntity) level.getBlockEntity(otherPos);
        var a = restored.getItem(0); var b = restoredOther.getItem(0);
        if (!(a.is(Items.GOLD_INGOT) && a.getCount() == 5 && b.is(Items.NETHER_STAR) && b.getCount() == 3
            || b.is(Items.GOLD_INGOT) && b.getCount() == 5 && a.is(Items.NETHER_STAR) && a.getCount() == 3))
            throw new AssertionError("Restored double chest contents differ");
        if (!level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3)).isEmpty()) throw new AssertionError("Double chest dropped items");
        System.out.println("SPACECRAFT_DOUBLE_CHEST_PASSED");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void furnaceRoundTrip(GameTestHelper h) { furnaceRoundTrip(h, Blocks.FURNACE, Items.IRON_ORE, Items.IRON_INGOT); }
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void blastFurnaceRoundTrip(GameTestHelper h) { furnaceRoundTrip(h, Blocks.BLAST_FURNACE, Items.IRON_ORE, Items.IRON_INGOT); }
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void smokerRoundTrip(GameTestHelper h) { furnaceRoundTrip(h, Blocks.SMOKER, Items.BEEF, Items.COOKED_BEEF); }

    private static void furnaceRoundTrip(GameTestHelper h, net.minecraft.world.level.block.Block block,
                                          net.minecraft.world.item.Item input, net.minecraft.world.item.Item output) {
        var level = h.getLevel();
        var rel = new BlockPos(2, 2, 2);
        var pos = h.absolutePos(rel);
        var assemblerPos = pos.above();
        h.setBlock(2, 1, 2, Blocks.STONE);
        h.setBlock(rel, block);
        h.setBlock(rel.above(), Spacecraft.PHYSICS_ASSEMBLER.get());
        var furnace = (net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity) level.getBlockEntity(pos);
        furnace.setItem(0, new ItemStack(input, 1));
        var player = FakePlayerFactory.getMinecraft(level);
        player.moveTo(pos.getX() + 3, pos.getY(), pos.getZ() + 3, 0, 0);
        AssemblerNetwork.assemble(player, assemblerPos, level.getBlockState(assemblerPos));
        var entities = level.getEntitiesOfClass(PhysicsBoxEntity.class, new AABB(pos).inflate(2));
        if (entities.size() != 1 || !level.getBlockState(pos).isAir()) throw new AssertionError("Furnace not assembled");
        PhysicsBoxEntity box = entities.get(0);
        if (!box.openCarriedFurnace(player)) throw new AssertionError("Moving furnace menu did not open");
        if (!(player.containerMenu instanceof net.minecraft.world.inventory.AbstractFurnaceMenu)) throw new AssertionError("Wrong furnace menu");
        player.containerMenu.getSlot(0).set(new ItemStack(input, 2));
        player.containerMenu.getSlot(1).set(new ItemStack(Items.COAL, 1));
        var afterEdit = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(pos, box.carriedBlock(), box.carriedBlockEntityData());
        if (!(afterEdit instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity edited)
                || edited.getItem(0).getCount() != 2 || !edited.getItem(1).is(Items.COAL))
            throw new AssertionError("Furnace menu changes not saved");
        player.closeContainer();
        h.runAfterDelay(240, () -> {
            try {
            var snapshot = box.saveWithoutId(new CompoundTag());
            var loaded = Spacecraft.PHYSICS_BOX.get().create(level);
            if (loaded == null) throw new AssertionError("Could not recreate furnace assembly");
            loaded.load(snapshot);
            var decoded = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(pos, box.carriedBlock(), loaded.carriedBlockEntityData());
            if (!(decoded instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity f)
                    || !f.getItem(2).is(output) || f.getItem(2).getCount() < 1)
                throw new AssertionError("Furnace did not smelt while moving");
            if (!level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3)).isEmpty()) throw new AssertionError("Furnace dropped contents");
            box.discard();
            var recoveredPos = BlockPos.containing(loaded.getX(), loaded.getY() + 0.5, loaded.getZ());
            if (!loaded.tryRecover(player)) throw new AssertionError("Furnace recovery failed");
            var recovered = level.getBlockEntity(recoveredPos);
            if (!(recovered instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity f2)
                    || !f2.getItem(2).is(output)) throw new AssertionError("Furnace contents not recovered");
            System.out.println("SPACECRAFT_MOVING_FURNACE_PASSED");
            h.succeed();
            } catch (Throwable error) { h.fail(error.toString()); }
        });
    }

    private static void chestRoundTrip(GameTestHelper h, boolean trapped) {
        var level = h.getLevel();
        var rel = new BlockPos(2, 2, 2);
        var chestPos = h.absolutePos(rel);
        var assemblerPos = chestPos.above();
        h.setBlock(2, 1, 2, Blocks.STONE);
        h.setBlock(rel, trapped ? Blocks.TRAPPED_CHEST : Blocks.CHEST);
        h.setBlock(rel.above(), Spacecraft.PHYSICS_ASSEMBLER.get());
        var chest = (ChestBlockEntity) level.getBlockEntity(chestPos);
        if (ChestSnapshot.canTake(level, chestPos, chest.getBlockState().setValue(ChestBlock.TYPE, ChestType.LEFT)))
            throw new AssertionError("Double chest half must be rejected");
        chest.setItem(0, new ItemStack(Items.DIAMOND, 17));
        chest.setItem(13, new ItemStack(Items.APPLE, 6));
        chest.setChanged();
        var player = FakePlayerFactory.getMinecraft(level);
        player.moveTo(chestPos.getX() + 4, chestPos.getY(), chestPos.getZ() + 4, 0, 0);
        AssemblerNetwork.assemble(player, assemblerPos, level.getBlockState(assemblerPos));
        if (!level.getBlockState(chestPos).isAir()) throw new AssertionError("Chest was not assembled");
        var entities = level.getEntitiesOfClass(PhysicsBoxEntity.class, new AABB(chestPos).inflate(2));
        if (entities.size() != 1) throw new AssertionError("Expected one assembly, got " + entities.size());
        if (!level.getEntitiesOfClass(ItemEntity.class, new AABB(chestPos).inflate(2)).isEmpty())
            throw new AssertionError("Chest dropped items during assembly");
        PhysicsBoxEntity original = entities.get(0);
        if (!original.openCarriedChest(player)) throw new AssertionError("Moving chest did not open");
        if (!(player.containerMenu instanceof net.minecraft.world.inventory.ChestMenu)) throw new AssertionError("Wrong menu");
        player.containerMenu.getSlot(0).set(new ItemStack(Items.GOLD_INGOT, 11));
        player.containerMenu.getSlot(1).set(new ItemStack(Items.NETHER_STAR, 2));
        // A second viewer must see the same live inventory, and saving while open must include edits.
        var other = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(
            java.util.UUID.fromString("ec5b8533-03d0-41b7-bd9f-7de4941a4718"), "SpacecraftTestViewer"));
        other.moveTo(chestPos.getX() + 3, chestPos.getY(), chestPos.getZ() + 3, 0, 0);
        if (!original.openCarriedChest(other)) throw new AssertionError("Second viewer could not open chest");
        if (!other.containerMenu.getSlot(0).getItem().is(Items.GOLD_INGOT)) throw new AssertionError("Viewers do not share inventory");
        other.containerMenu.getSlot(2).set(new ItemStack(Items.EMERALD, 3));
        if (!player.containerMenu.getSlot(2).getItem().is(Items.EMERALD)) throw new AssertionError("Concurrent edit not visible");
        CompoundTag saved = original.saveWithoutId(new CompoundTag());
        player.closeContainer();
        other.closeContainer();
        original.discard();
        PhysicsBoxEntity reloaded = Spacecraft.PHYSICS_BOX.get().create(level);
        if (reloaded == null) throw new AssertionError("Could not recreate assembly");
        reloaded.load(saved);
        // A blocked restore must leave its snapshot available for a later retry.
        level.setBlock(assemblerPos, Blocks.STONE.defaultBlockState(), 3);
        if (reloaded.tryRecover(player)) throw new AssertionError("Blocked recovery unexpectedly succeeded");
        if (reloaded.carriedBlockEntityData() == null) throw new AssertionError("Blocked recovery lost chest data");
        level.setBlock(assemblerPos, Blocks.AIR.defaultBlockState(), 3);
        if (!reloaded.tryRecover(player)) throw new AssertionError("Recovery failed");
        if (!level.getBlockState(chestPos).is(trapped ? Blocks.TRAPPED_CHEST : Blocks.CHEST))
            throw new AssertionError("Chest type changed during round trip");
        var restored = level.getBlockEntity(chestPos);
        if (!(restored instanceof ChestBlockEntity c)) throw new AssertionError("Chest block entity missing");
        if (!c.getItem(0).is(Items.GOLD_INGOT) || c.getItem(0).getCount() != 11
            || !c.getItem(1).is(Items.NETHER_STAR) || c.getItem(1).getCount() != 2
            || !c.getItem(2).is(Items.EMERALD) || c.getItem(2).getCount() != 3
            || !c.getItem(13).is(Items.APPLE) || c.getItem(13).getCount() != 6)
            throw new AssertionError("Chest contents changed during round trip");
        if (!level.getEntitiesOfClass(ItemEntity.class, new AABB(chestPos).inflate(2)).isEmpty())
            throw new AssertionError("Recovery dropped or duplicated items");
        System.out.println("SPACECRAFT_MOVING_CHEST_MENU_PASSED");
        h.succeed();
    }
}
