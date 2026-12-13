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

    public MovingChestInventory(PhysicsBoxEntity owner, ChestBlockEntity source) {
        super(27);
        this.owner = owner;
        for (int i = 0; i < getContainerSize(); i++) setItem(i, source.getItem(i).copy());
        loading = false;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (!loading) writeSnapshot();
    }

    void writeSnapshot() {
        CompoundTag data = owner.carriedBlockEntityData();
        if (data == null) throw new IllegalStateException("Missing moving chest snapshot");
        var items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < getContainerSize(); i++) items.set(i, getItem(i).copy());
        data.remove("Items");
        data.remove("LootTable");
        data.remove("LootTableSeed");
        ContainerHelper.saveAllItems(data, items);
        owner.updateCarriedBlockEntityData(data);
    }

    @Override
    public boolean stillValid(Player player) {
        return !owner.isRemoved() && owner.isAssembled() && player instanceof ServerPlayer
            && player.level() == owner.level() && player.isAlive() && !player.isSpectator()
            && player.distanceToSqr(owner) <= 64.0
            && ((ServerPlayer) player).serverLevel().mayInteract(player, owner.blockPosition());
    }
}
