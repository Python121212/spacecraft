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
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void chestRoundTrip(GameTestHelper h) { chestRoundTrip(h, false); }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void trappedChestRoundTrip(GameTestHelper h) { chestRoundTrip(h, true); }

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
