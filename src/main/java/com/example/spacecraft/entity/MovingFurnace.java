package com.example.spacecraft.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Detached vanilla-style furnace: never writes a block into the real world while ticking. */
public final class MovingFurnace extends AbstractFurnaceBlockEntity {
    private final PhysicsBoxEntity owner;
    private final RecipeType<? extends AbstractCookingRecipe> cookingType;
    private boolean ready;

    public MovingFurnace(PhysicsBoxEntity owner, BlockPos pos, BlockState state) {
        super(state.is(Blocks.SMOKER) ? BlockEntityType.SMOKER : state.is(Blocks.BLAST_FURNACE)
                ? BlockEntityType.BLAST_FURNACE : BlockEntityType.FURNACE,
            pos, state, state.is(Blocks.SMOKER) ? RecipeType.SMOKING : state.is(Blocks.BLAST_FURNACE)
                ? RecipeType.BLASTING : RecipeType.SMELTING);
        this.owner = owner;
        this.cookingType = state.is(Blocks.SMOKER) ? RecipeType.SMOKING : state.is(Blocks.BLAST_FURNACE)
            ? RecipeType.BLASTING : RecipeType.SMELTING;
        setLevel(owner.level());
    }

    public void start() { ready = true; }
    @Override public void setChanged() { if (ready) owner.updateCarriedBlockEntityData(saveWithFullMetadata()); }
    @Override public boolean stillValid(Player player) {
        return !owner.isRemoved() && owner.isAssembled() && player instanceof ServerPlayer serverPlayer
            && player.level() == owner.level() && player.isAlive() && !player.isSpectator()
            && player.distanceToSqr(owner) <= 64 && serverPlayer.serverLevel().mayInteract(player, owner.blockPosition());
    }
    @Override protected Component getDefaultName() {
        return Component.translatable(cookingType == RecipeType.SMOKING ? "container.smoker"
            : cookingType == RecipeType.BLASTING ? "container.blast_furnace" : "container.furnace");
    }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return cookingType == RecipeType.SMOKING ? new SmokerMenu(id, inventory, this, dataAccess)
            : cookingType == RecipeType.BLASTING ? new BlastFurnaceMenu(id, inventory, this, dataAccess)
            : new FurnaceMenu(id, inventory, this, dataAccess);
    }
    @Override protected int getBurnDuration(ItemStack stack) {
        int duration = super.getBurnDuration(stack);
        return cookingType == RecipeType.SMELTING ? duration : duration / 2;
    }

    public void tickMoving() {
        int burn = dataAccess.get(0), burnDuration = dataAccess.get(1);
        int progress = dataAccess.get(2), total = dataAccess.get(3);
        boolean wasLit = burn > 0;
        if (burn > 0) --burn;
        ItemStack fuel = items.get(1);
        AbstractCookingRecipe recipe = level.getRecipeManager().getRecipeFor(cookingType, this, level).orElse(null);
        if (burn > 0 || (!fuel.isEmpty() && !items.get(0).isEmpty())) {
            if (burn == 0 && canSmelt(recipe)) {
                burn = getBurnDuration(fuel);
                burnDuration = burn;
                if (burn > 0) {
                    if (fuel.hasCraftingRemainingItem()) items.set(1, fuel.getCraftingRemainingItem());
                    else {
                        fuel.shrink(1);
                        if (fuel.isEmpty()) items.set(1, fuel.getCraftingRemainingItem());
                    }
                }
            }
            if (burn > 0 && canSmelt(recipe)) {
                if (++progress >= Math.max(1, total)) {
                    progress = 0;
                    total = recipe.getCookingTime();
                    ItemStack result = recipe.assemble(this, level.registryAccess());
                    ItemStack output = items.get(2);
                    if (output.isEmpty()) items.set(2, result.copy()); else output.grow(result.getCount());
                    if (items.get(0).is(Blocks.WET_SPONGE.asItem()) && items.get(1).is(Items.BUCKET)) items.set(1, new ItemStack(Items.WATER_BUCKET));
                    items.get(0).shrink(1);
                    setRecipeUsed(recipe);
                }
            } else progress = 0;
        } else if (progress > 0) progress = Mth.clamp(progress - 2, 0, total);
        dataAccess.set(0, burn); dataAccess.set(1, burnDuration); dataAccess.set(2, progress); dataAccess.set(3, total);
        if (wasLit != (burn > 0)) owner.setFurnaceLit(burn > 0);
        setChanged();
    }
    private boolean canSmelt(AbstractCookingRecipe recipe) {
        if (recipe == null || items.get(0).isEmpty()) return false;
        ItemStack result = recipe.assemble(this, level.registryAccess());
        ItemStack output = items.get(2);
        return !result.isEmpty() && (output.isEmpty() || (ItemStack.isSameItemSameTags(output, result)
            && output.getCount() + result.getCount() <= Math.min(getMaxStackSize(), output.getMaxStackSize())));
    }
}
