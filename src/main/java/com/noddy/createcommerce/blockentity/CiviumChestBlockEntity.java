package com.noddy.createcommerce.blockentity;

import com.noddy.createcommerce.land.LandPlot;
import com.noddy.createcommerce.land.LandSavedData;
import com.noddy.createcommerce.land.ShopRecord;
import com.noddy.createcommerce.land.ShopSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/** A persistent 27-slot shop stock container with a vanilla chest menu and item-handler capability. */
public final class CiviumChestBlockEntity extends BaseContainerBlockEntity {
    public static final int SIZE = 27;
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private final IItemHandler itemHandler = new ChestItemHandler();

    public CiviumChestBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CIVIUM_CHEST.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!(level instanceof ServerLevel serverLevel)) return;
        var dimension = serverLevel.dimension().location();
        LandPlot plot = LandSavedData.get(serverLevel)
                .getPlotAt(dimension, worldPosition.getX(), worldPosition.getZ()).orElse(null);
        if (plot == null) return;
        ShopSavedData shopData = ShopSavedData.get(serverLevel);
        ShopRecord shop = shopData.getShops().stream()
                .filter(candidate -> candidate.plotId().equals(plot.id()) && candidate.dimension().equals(dimension))
                .findFirst().orElse(null);
        if (shop != null) shopData.registerInfrastructure(shop, worldPosition, "civium_chest");
        else shopData.registerLegacyInfrastructure(plot, dimension, worldPosition, "civium_chest");
    }

    @Override
    public int getContainerSize() { return SIZE; }

    @Override
    protected NonNullList<ItemStack> getItems() { return items; }

    @Override
    protected void setItems(NonNullList<ItemStack> items) { this.items = items; }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.create_commerce.civium_chest");
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return ChestMenu.threeRows(containerId, inventory, this);
    }

    public IItemHandler getItemHandler() { return itemHandler; }

    private final class ChestItemHandler implements IItemHandler {
        @Override public int getSlots() { return SIZE; }

        @Override
        public ItemStack getStackInSlot(int slot) {
            if (slot < 0 || slot >= SIZE) return ItemStack.EMPTY;
            return items.get(slot).copy();
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || slot < 0 || slot >= SIZE) return stack;
            ItemStack current = items.get(slot);
            if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, stack)) return stack;
            int limit = Math.min(64, stack.getMaxStackSize());
            int present = current.isEmpty() ? 0 : current.getCount();
            int accepted = Math.min(stack.getCount(), Math.max(0, limit - present));
            if (accepted <= 0) return stack;
            if (!simulate) {
                ItemStack updated = current.isEmpty() ? stack.copyWithCount(accepted) : current.copy();
                if (!current.isEmpty()) updated.grow(accepted);
                setItem(slot, updated);
            }
            if (accepted == stack.getCount()) return ItemStack.EMPTY;
            ItemStack remainder = stack.copy();
            remainder.shrink(accepted);
            return remainder;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot < 0 || slot >= SIZE || amount <= 0) return ItemStack.EMPTY;
            ItemStack current = items.get(slot);
            if (current.isEmpty()) return ItemStack.EMPTY;
            int taken = Math.min(amount, current.getCount());
            ItemStack result = current.copyWithCount(taken);
            if (!simulate) {
                ItemStack remaining = current.copy();
                remaining.shrink(taken);
                setItem(slot, remaining.isEmpty() ? ItemStack.EMPTY : remaining);
            }
            return result;
        }

        @Override public int getSlotLimit(int slot) { return slot >= 0 && slot < SIZE ? 64 : 0; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return slot >= 0 && slot < SIZE && !stack.isEmpty(); }
    }
}
