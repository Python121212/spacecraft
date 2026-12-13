package com.example.spacecraft.entity;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** Server-only live inventory, mirrored to the assembly's persisted chest NBT on every change. */
public final class MovingChestInventory extends SimpleContainer {
    private final PhysicsBoxEntity owner;
    private boolean loading = true;

    public MovingChestInventory(PhysicsBoxEntity owner, ChestBlockEntity source, ChestBlockEntity partner, boolean sourceFirst) {
        super(partner == null ? 27 : 54);
        this.owner = owner;
        ChestBlockEntity first = partner == null || sourceFirst ? source : partner;
        ChestBlockEntity second = partner == null ? null : sourceFirst ? partner : source;
        for (int i = 0; i < 27; i++) setItem(i, first.getItem(i).copy());
        if (second != null) for (int i = 0; i < 27; i++) setItem(i + 27, second.getItem(i).copy());
        loading = false;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (!loading) writeSnapshot();
    }

    void writeSnapshot() {
        boolean sourceFirst = !owner.hasDoubleChest() || owner.carriedBlock().getValue(net.minecraft.world.level.block.ChestBlock.TYPE)
            == net.minecraft.world.level.block.state.properties.ChestType.RIGHT;
        writeHalf(owner.carriedBlockEntityData(), sourceFirst ? 0 : 27, false);
        if (owner.hasDoubleChest()) writeHalf(owner.extraChestData(), sourceFirst ? 27 : 0, true);
    }

    private void writeHalf(CompoundTag data, int offset, boolean extra) {
        if (data == null) throw new IllegalStateException("Missing moving chest snapshot");
        var items = NonNullList.withSize(27, ItemStack.EMPTY);
        for (int i = 0; i < 27; i++) items.set(i, getItem(i + offset).copy());
        data.remove("Items"); data.remove("LootTable"); data.remove("LootTableSeed");
        ContainerHelper.saveAllItems(data, items);
        if (extra) owner.updateExtraChestData(data); else owner.updateCarriedBlockEntityData(data);
    }

    @Override
    public boolean stillValid(Player player) {
        return !owner.isRemoved() && owner.isAssembled() && player instanceof ServerPlayer
            && player.level() == owner.level() && player.isAlive() && !player.isSpectator()
            && player.distanceToSqr(owner) <= 64.0
            && ((ServerPlayer) player).serverLevel().mayInteract(player, owner.blockPosition());
    }
}
