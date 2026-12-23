package com.noddy.createcommerce.blockentity;

import com.noddy.createcommerce.economy.EconomyService;
import com.noddy.createcommerce.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Shop hub storage. Its visible 27-slot inventory is the owner/automation payment output and
 * accepts only authentic Commerce Coins. Customer purchases are kept in separate UUID-owned
 * collection inventories and cannot be accessed by another customer.
 */
public final class ShopBlockEntity extends BaseContainerBlockEntity {
    public static final int PAYMENT_SIZE = 27;
    public static final int COLLECTION_SIZE = 27;

    private NonNullList<ItemStack> paymentItems = NonNullList.withSize(PAYMENT_SIZE, ItemStack.EMPTY);
    private final Map<UUID, NonNullList<ItemStack>> customerCollections = new HashMap<>();
    private final IItemHandler paymentHandler = new PaymentItemHandler();

    public ShopBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SHOP_BLOCK.get(), pos, state);
    }

    @Override public int getContainerSize() { return PAYMENT_SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return paymentItems; }
    @Override protected void setItems(NonNullList<ItemStack> items) { paymentItems = items; }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.create_commerce.shop_payment_output");
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return ChestMenu.threeRows(containerId, inventory, this);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot >= 0 && slot < PAYMENT_SIZE && EconomyService.isValidCoin(stack);
    }

    public IItemHandler getPaymentHandler() { return paymentHandler; }

    public long getPaymentCapacity() {
        long capacity = 0L;
        for (ItemStack stack : paymentItems) {
            if (stack.isEmpty()) capacity += 64L;
            else if (EconomyService.isValidCoin(stack)) capacity += Math.max(0, 64 - stack.getCount());
        }
        return capacity;
    }

    public boolean canAcceptPayment(long amount) {
        return amount >= 0L && getPaymentCapacity() >= amount;
    }

    public boolean depositCoins(long amount) {
        if (amount < 0L || !canAcceptPayment(amount)) return false;
        long remaining = amount;
        for (int i = 0; i < paymentItems.size() && remaining > 0L; i++) {
            ItemStack current = paymentItems.get(i);
            if (!current.isEmpty() && !EconomyService.isValidCoin(current)) continue;
            int present = current.isEmpty() ? 0 : current.getCount();
            int moved = (int) Math.min(remaining, 64L - present);
            if (moved <= 0) continue;
            if (current.isEmpty()) paymentItems.set(i, new ItemStack(ModItems.COMMERCE_COIN.get(), moved));
            else current.grow(moved);
            remaining -= moved;
        }
        setChanged();
        return remaining == 0L;
    }

    public List<ItemStack> snapshotPayment() {
        List<ItemStack> snapshot = new ArrayList<>(PAYMENT_SIZE);
        for (ItemStack stack : paymentItems) snapshot.add(stack.copy());
        return snapshot;
    }

    public void restorePayment(List<ItemStack> snapshot) {
        for (int i = 0; i < PAYMENT_SIZE; i++) {
            paymentItems.set(i, i < snapshot.size() ? snapshot.get(i).copy() : ItemStack.EMPTY);
        }
        setChanged();
    }

    public List<ItemStack> getCollection(UUID customer) {
        NonNullList<ItemStack> stored = customerCollections.get(customer);
        if (stored == null) return List.of();
        List<ItemStack> result = new ArrayList<>();
        for (ItemStack stack : stored) if (!stack.isEmpty()) result.add(stack.copy());
        return List.copyOf(result);
    }

    public List<ItemStack> snapshotCollection(UUID customer) {
        NonNullList<ItemStack> stored = customerCollections.get(customer);
        List<ItemStack> result = new ArrayList<>(COLLECTION_SIZE);
        for (int i = 0; i < COLLECTION_SIZE; i++) {
            result.add(stored == null ? ItemStack.EMPTY : stored.get(i).copy());
        }
        return result;
    }

    public void restoreCollection(UUID customer, List<ItemStack> snapshot) {
        NonNullList<ItemStack> restored = NonNullList.withSize(COLLECTION_SIZE, ItemStack.EMPTY);
        for (int i = 0; i < Math.min(COLLECTION_SIZE, snapshot.size()); i++) restored.set(i, snapshot.get(i).copy());
        if (isEmpty(restored)) customerCollections.remove(customer);
        else customerCollections.put(customer, restored);
        setChanged();
    }

    public boolean canStoreCollection(UUID customer, List<ItemStack> products) {
        NonNullList<ItemStack> simulated = NonNullList.withSize(COLLECTION_SIZE, ItemStack.EMPTY);
        NonNullList<ItemStack> existing = customerCollections.get(customer);
        if (existing != null) {
            for (int i = 0; i < COLLECTION_SIZE; i++) simulated.set(i, existing.get(i).copy());
        }
        for (ItemStack product : products) {
            if (!insertInto(simulated, product.copy())) return false;
        }
        return true;
    }

    public boolean storeCollection(UUID customer, List<ItemStack> products) {
        if (!canStoreCollection(customer, products)) return false;
        NonNullList<ItemStack> stored = customerCollections.computeIfAbsent(customer,
                ignored -> NonNullList.withSize(COLLECTION_SIZE, ItemStack.EMPTY));
        for (ItemStack product : products) {
            if (!insertInto(stored, product.copy())) return false;
        }
        setChanged();
        return true;
    }

    public List<ItemStack> takeCollection(UUID customer) {
        NonNullList<ItemStack> stored = customerCollections.remove(customer);
        if (stored == null) return List.of();
        List<ItemStack> result = new ArrayList<>();
        for (ItemStack stack : stored) if (!stack.isEmpty()) result.add(stack.copy());
        setChanged();
        return List.copyOf(result);
    }

    public boolean hasCollection(UUID customer) {
        NonNullList<ItemStack> stored = customerCollections.get(customer);
        return stored != null && !isEmpty(stored);
    }

    private static boolean insertInto(NonNullList<ItemStack> slots, ItemStack stack) {
        if (stack.isEmpty()) return true;
        int remaining = stack.getCount();
        for (int i = 0; i < slots.size() && remaining > 0; i++) {
            ItemStack current = slots.get(i);
            if (current.isEmpty() || !ItemStack.isSameItemSameComponents(current, stack)) continue;
            int room = current.getMaxStackSize() - current.getCount();
            int moved = Math.min(remaining, Math.max(0, room));
            if (moved > 0) {
                current.grow(moved);
                remaining -= moved;
            }
        }
        for (int i = 0; i < slots.size() && remaining > 0; i++) {
            if (!slots.get(i).isEmpty()) continue;
            int moved = Math.min(remaining, stack.getMaxStackSize());
            slots.set(i, stack.copyWithCount(moved));
            remaining -= moved;
        }
        return remaining == 0;
    }

    private static boolean isEmpty(NonNullList<ItemStack> stacks) {
        for (ItemStack stack : stacks) if (!stack.isEmpty()) return false;
        return true;
    }

    /** Drops payment and uncollected customer goods if the Shop Block itself is destroyed. */
    public void dropAllContents() {
        if (level == null || level.isClientSide()) return;
        Containers.dropContents(level, worldPosition, this);
        for (NonNullList<ItemStack> collection : customerCollections.values()) {
            for (ItemStack stack : collection) {
                if (!stack.isEmpty()) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack.copy());
            }
        }
        customerCollections.clear();
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag savedCollections = new ListTag();
        for (Map.Entry<UUID, NonNullList<ItemStack>> entry : customerCollections.entrySet()) {
            CompoundTag ownerTag = new CompoundTag();
            ownerTag.putUUID("Customer", entry.getKey());
            ListTag savedItems = new ListTag();
            for (int i = 0; i < entry.getValue().size(); i++) {
                ItemStack stack = entry.getValue().get(i);
                if (stack.isEmpty()) continue;
                CompoundTag itemTag = new CompoundTag();
                itemTag.putInt("Slot", i);
                itemTag.put("Stack", stack.save(registries));
                savedItems.add(itemTag);
            }
            ownerTag.put("Items", savedItems);
            savedCollections.add(ownerTag);
        }
        tag.put("CustomerCollections", savedCollections);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        customerCollections.clear();
        ListTag savedCollections = tag.getList("CustomerCollections", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedCollections.size(); i++) {
            CompoundTag ownerTag = savedCollections.getCompound(i);
            if (!ownerTag.hasUUID("Customer")) continue;
            UUID customer = ownerTag.getUUID("Customer");
            NonNullList<ItemStack> items = NonNullList.withSize(COLLECTION_SIZE, ItemStack.EMPTY);
            ListTag savedItems = ownerTag.getList("Items", Tag.TAG_COMPOUND);
            for (int j = 0; j < savedItems.size(); j++) {
                CompoundTag itemTag = savedItems.getCompound(j);
                int slot = itemTag.getInt("Slot");
                if (slot < 0 || slot >= COLLECTION_SIZE) continue;
                items.set(slot, ItemStack.parseOptional(registries, itemTag.getCompound("Stack")));
            }
            if (!isEmpty(items)) customerCollections.put(customer, items);
        }
    }

    private final class PaymentItemHandler implements IItemHandler {
        @Override public int getSlots() { return PAYMENT_SIZE; }
        @Override public ItemStack getStackInSlot(int slot) {
            return slot < 0 || slot >= PAYMENT_SIZE ? ItemStack.EMPTY : paymentItems.get(slot).copy();
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (slot < 0 || slot >= PAYMENT_SIZE || stack.isEmpty() || !EconomyService.isValidCoin(stack)) return stack;
            ItemStack current = paymentItems.get(slot);
            if (!current.isEmpty() && !EconomyService.isValidCoin(current)) return stack;
            int present = current.isEmpty() ? 0 : current.getCount();
            int moved = Math.min(stack.getCount(), 64 - present);
            if (moved <= 0) return stack;
            if (!simulate) {
                if (current.isEmpty()) paymentItems.set(slot, stack.copyWithCount(moved));
                else current.grow(moved);
                setChanged();
            }
            if (moved == stack.getCount()) return ItemStack.EMPTY;
            ItemStack remainder = stack.copy();
            remainder.shrink(moved);
            return remainder;
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot < 0 || slot >= PAYMENT_SIZE || amount <= 0) return ItemStack.EMPTY;
            ItemStack current = paymentItems.get(slot);
            if (current.isEmpty() || !EconomyService.isValidCoin(current)) return ItemStack.EMPTY;
            int moved = Math.min(amount, current.getCount());
            ItemStack result = current.copyWithCount(moved);
            if (!simulate) {
                current.shrink(moved);
                if (current.isEmpty()) paymentItems.set(slot, ItemStack.EMPTY);
                setChanged();
            }
            return result;
        }
        @Override public int getSlotLimit(int slot) { return slot >= 0 && slot < PAYMENT_SIZE ? 64 : 0; }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return slot >= 0 && slot < PAYMENT_SIZE && EconomyService.isValidCoin(stack);
        }
    }
}
