package com.example.spacecraft.entity;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.level.block.Blocks;

/** Vanilla crafting grid, bound to a moving assembly rather than a stationary block. */
public final class MovingCraftingMenu extends CraftingMenu {
    private final PhysicsBoxEntity owner;
    public MovingCraftingMenu(int id, Inventory inventory, PhysicsBoxEntity owner) {
        // Vanilla crafting needs a level to calculate recipes and return grid items on close;
        // no block is placed or mutated through this access.
        super(id, inventory, ContainerLevelAccess.create(owner.level(), owner.blockPosition()));
        this.owner = owner;
    }
    public boolean belongsTo(PhysicsBoxEntity box) { return owner == box; }
    @Override public boolean stillValid(Player player) {
        return !owner.isRemoved() && owner.isAssembled() && owner.carriedBlock().is(Blocks.CRAFTING_TABLE)
            && player instanceof ServerPlayer serverPlayer && player.level() == owner.level()
            && player.isAlive() && !player.isSpectator() && player.distanceToSqr(owner) <= 64
            && serverPlayer.serverLevel().mayInteract(player, owner.blockPosition());
    }
}
