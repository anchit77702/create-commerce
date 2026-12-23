package com.noddy.createcommerce.retail;

import com.noddy.createcommerce.blockentity.CiviumChestBlockEntity;
import com.noddy.createcommerce.blockentity.DisplayTableBlockEntity;
import com.noddy.createcommerce.blockentity.ShopBlockEntity;
import com.noddy.createcommerce.economy.EconomyService;
import com.noddy.createcommerce.land.ShopRecord;
import com.noddy.createcommerce.land.ShopSavedData;
import com.noddy.createcommerce.land.ShoppingSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Server-authoritative, all-or-nothing single-player checkout and collection flow. */
public final class CheckoutService {
    private CheckoutService() { }

    private record ChestSlotKey(BlockPos chest, int slot) {
        private ChestSlotKey { chest = chest.immutable(); }
    }
    private record CoinTake(int slot, int amount, boolean offhand) { }

    public static boolean checkout(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        ShoppingSavedData shopping = ShoppingSavedData.get(level);
        ShoppingSavedData.ShoppingSession session = shopping.getSession(player.getUUID()).orElse(null);
        if (session == null) return fail(player, "You have no active Shopping Clipboard. Visit a Shop Block first.");
        List<ShoppingSavedData.CartLine> lines = session.lines();
        if (lines.isEmpty()) return fail(player, "Your Shopping Clipboard is empty.");
        if (!level.dimension().location().equals(session.dimension())) {
            return fail(player, "Return to the shop's dimension before checking out.");
        }

        ShopSavedData shopData = ShopSavedData.get(level);
        ShopRecord shop = shopData.getShopById(session.shopId()).orElse(null);
        if (shop == null || !shop.dimension().equals(level.dimension().location())) {
            return fail(player, "This shop registration no longer exists in this dimension.");
        }
        if (!shopData.hasInfrastructureKindForShop(shop.id(), "customer_collection_point")) {
            return fail(player, "This shop has no Customer Collection Point. The owner must place one inside the configured shop boundary before customers can check out.");
        }
        BlockPos shopPos = shop.shopBlockPos();
        if (player.distanceToSqr(shopPos.getX() + 0.5D, shopPos.getY() + 0.5D, shopPos.getZ() + 0.5D) > 64.0D) {
            return fail(player, "Return to within 8 blocks of the Shop Block to complete checkout.");
        }
        if (!level.hasChunkAt(shopPos) || !(level.getBlockEntity(shopPos) instanceof ShopBlockEntity shopBlock)) {
            return fail(player, "The Shop Block is not loaded or its payment/collection storage is unavailable.");
        }

        long totalCoins = 0L;
        long totalItems = 0L;
        Map<ChestSlotKey, Integer> stockTakes = new LinkedHashMap<>();
        Map<BlockPos, CiviumChestBlockEntity> chests = new HashMap<>();
        List<ItemStack> collectionGoods = new ArrayList<>();

        // Validate every listing and stage cumulative stock removals. Cumulative planning
        // prevents two display tables linked to the same chest from counting the same item twice.
        for (ShoppingSavedData.CartLine line : lines) {
            BlockPos displayPos = line.displayPos();
            if (!level.hasChunkAt(displayPos)) return fail(player, "A Display Table chunk is not loaded. No payment or stock was changed.");
            ShopRecord currentShop = ShopSavedData.get(level)
                    .getShopContainingXZ(level.dimension().location(), displayPos.getX(), displayPos.getZ()).orElse(null);
            if (currentShop == null || !currentShop.id().equals(session.shopId())) {
                return fail(player, "A cart listing is no longer inside this shop. No payment or stock was changed.");
            }
            if (!(level.getBlockEntity(displayPos) instanceof DisplayTableBlockEntity display)) {
                return fail(player, "A cart listing's Display Table was removed. No payment or stock was changed.");
            }
            ItemStack currentProduct = display.getDisplayedItem();
            if (currentProduct.isEmpty() || !ItemStack.isSameItemSameComponents(currentProduct, line.product())) {
                return fail(player, "A listing changed after it was added. Remove or refresh that cart line before checkout.");
            }
            BlockPos chestPos = display.getLinkedChest();
            if (chestPos == null || !level.hasChunkAt(chestPos)
                    || !(level.getBlockEntity(chestPos) instanceof CiviumChestBlockEntity chest)) {
                return fail(player, "A product has no available linked Civium Chest. No payment or stock was changed.");
            }
            chests.put(chestPos.immutable(), chest);

            long lineTotal;
            try {
                lineTotal = Math.multiplyExact((long) line.quantity(), line.lockedUnitPrice());
                totalCoins = Math.addExact(totalCoins, lineTotal);
                totalItems = Math.addExact(totalItems, line.quantity());
            } catch (ArithmeticException exception) {
                return fail(player, "The order total is too large to process safely.");
            }
            if (line.lockedUnitPrice() <= 0L) return fail(player, "A cart line has an invalid locked price.");

            int remaining = line.quantity();
            for (int slot = 0; slot < chest.getContainerSize() && remaining > 0; slot++) {
                ItemStack stored = chest.getItem(slot);
                if (stored.isEmpty() || !ItemStack.isSameItemSameComponents(stored, line.product())) continue;
                ChestSlotKey key = new ChestSlotKey(chestPos, slot);
                int alreadyPlanned = stockTakes.getOrDefault(key, 0);
                int available = stored.getCount() - alreadyPlanned;
                int take = Math.min(remaining, Math.max(0, available));
                if (take > 0) {
                    stockTakes.put(key, alreadyPlanned + take);
                    remaining -= take;
                }
            }
            if (remaining > 0) {
                long available = 0L;
                for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                    ItemStack stored = chest.getItem(slot);
                    if (stored.isEmpty() || !ItemStack.isSameItemSameComponents(stored, line.product())) continue;
                    available += Math.max(0, stored.getCount() - stockTakes.getOrDefault(new ChestSlotKey(chestPos, slot), 0));
                }
                return fail(player, "Insufficient stock for " + line.product().getHoverName().getString()
                        + ": need " + line.quantity() + ", only " + (line.quantity() - remaining + available) + " can be supplied. No payment or goods were moved.");
            }
            addProductStacks(collectionGoods, line.product(), line.quantity());
        }

        if (totalCoins <= 0L) return fail(player, "The order total must be greater than zero.");
        if (!shopBlock.canAcceptPayment(totalCoins)) {
            return fail(player, "The Shop Block payment output cannot hold " + totalCoins
                    + " Coins. The owner must clear its payment inventory before checkout. No payment or stock was changed.");
        }
        if (!shopBlock.canStoreCollection(player.getUUID(), collectionGoods)) {
            return fail(player, "Your customer collection at this Shop Block is full. Collect your previous purchase first. No payment or stock was changed.");
        }

        Inventory inventory = player.getInventory();
        List<CoinTake> coinTakes = planCoinPayment(inventory, totalCoins);
        if (coinTakes == null) {
            return fail(player, "You do not carry enough authentic Commerce Coins. Required: " + totalCoins
                    + ", carried: " + EconomyService.countCoins(player) + ". No payment or stock was changed.");
        }

        // Snapshot every mutable participant before committing. Checkout runs synchronously on
        // the logical server thread, so no other player action can interleave this commit.
        Map<BlockPos, List<ItemStack>> chestSnapshots = new HashMap<>();
        for (Map.Entry<BlockPos, CiviumChestBlockEntity> entry : chests.entrySet()) {
            List<ItemStack> snapshot = new ArrayList<>();
            for (int i = 0; i < entry.getValue().getContainerSize(); i++) snapshot.add(entry.getValue().getItem(i).copy());
            chestSnapshots.put(entry.getKey(), snapshot);
        }
        List<ItemStack> paymentSnapshot = shopBlock.snapshotPayment();
        List<ItemStack> collectionSnapshot = shopBlock.snapshotCollection(player.getUUID());
        List<ItemStack> playerSnapshot = new ArrayList<>();
        for (ItemStack stack : inventory.items) playerSnapshot.add(stack.copy());
        List<ItemStack> offhandSnapshot = new ArrayList<>();
        for (ItemStack stack : inventory.offhand) offhandSnapshot.add(stack.copy());

        try {
            // Remove the stock staged by the validation phase.
            for (Map.Entry<ChestSlotKey, Integer> entry : stockTakes.entrySet()) {
                CiviumChestBlockEntity chest = chests.get(entry.getKey().chest());
                ItemStack stored = chest.getItem(entry.getKey().slot()).copy();
                if (stored.getCount() < entry.getValue()) throw new IllegalStateException("Stock changed during checkout.");
                stored.shrink(entry.getValue());
                chest.setItem(entry.getKey().slot(), stored.isEmpty() ? ItemStack.EMPTY : stored);
            }

            // Withdraw exactly the cart total from authentic physical coin stacks.
            for (CoinTake take : coinTakes) {
                ItemStack stack = take.offhand()
                        ? inventory.offhand.get(take.slot()) : inventory.items.get(take.slot());
                if (!EconomyService.isValidCoin(stack) || stack.getCount() < take.amount()) {
                    throw new IllegalStateException("The customer's currency changed during checkout.");
                }
                stack.shrink(take.amount());
                if (stack.isEmpty()) {
                    if (take.offhand()) inventory.offhand.set(take.slot(), ItemStack.EMPTY);
                    else inventory.items.set(take.slot(), ItemStack.EMPTY);
                }
            }

            if (!shopBlock.depositCoins(totalCoins)) throw new IllegalStateException("Payment output changed during checkout.");
            if (!shopBlock.storeCollection(player.getUUID(), collectionGoods)) throw new IllegalStateException("Customer collection changed during checkout.");

            SalesSavedData.get(level).recordSale(shop.id(), player.getUUID(), shop.name(), totalCoins,
                    totalItems, lines.size(), level.getGameTime(), level.dimension().location(), shopPos);
            shopping.clearLines(player.getUUID());
            inventory.setChanged();
            player.containerMenu.broadcastChanges();
            level.sendBlockUpdated(shopPos, level.getBlockState(shopPos), level.getBlockState(shopPos), 3);
            player.sendSystemMessage(Component.literal("Checkout complete at " + shop.name() + ": " + totalItems
                    + " item(s) purchased for " + totalCoins + " Commerce Coins."));
            player.sendSystemMessage(Component.literal("Your goods are waiting at this shop's Customer Collection Point. Right-click the point to collect them."));
            ShoppingCartService.sendSummary(player);
            return true;
        } catch (RuntimeException exception) {
            for (Map.Entry<BlockPos, List<ItemStack>> entry : chestSnapshots.entrySet()) {
                CiviumChestBlockEntity chest = chests.get(entry.getKey());
                for (int i = 0; i < entry.getValue().size(); i++) chest.setItem(i, entry.getValue().get(i).copy());
            }
            shopBlock.restorePayment(paymentSnapshot);
            shopBlock.restoreCollection(player.getUUID(), collectionSnapshot);
            for (int i = 0; i < playerSnapshot.size(); i++) inventory.items.set(i, playerSnapshot.get(i).copy());
            for (int i = 0; i < offhandSnapshot.size(); i++) inventory.offhand.set(i, offhandSnapshot.get(i).copy());
            inventory.setChanged();
            player.containerMenu.broadcastChanges();
            return fail(player, "Checkout was cancelled and rolled back: " + safeMessage(exception));
        }
    }

    private static void addProductStacks(List<ItemStack> output, ItemStack product, int quantity) {
        int remaining = quantity;
        int stackLimit = Math.max(1, product.getMaxStackSize());
        while (remaining > 0) {
            int amount = Math.min(remaining, stackLimit);
            output.add(product.copyWithCount(amount));
            remaining -= amount;
        }
    }

    private static List<CoinTake> planCoinPayment(Inventory inventory, long required) {
        long remaining = required;
        List<CoinTake> result = new ArrayList<>();
        for (int i = 0; i < inventory.items.size() && remaining > 0L; i++) {
            ItemStack stack = inventory.items.get(i);
            if (!EconomyService.isValidCoin(stack)) continue;
            int take = (int) Math.min(remaining, stack.getCount());
            result.add(new CoinTake(i, take, false));
            remaining -= take;
        }
        for (int i = 0; i < inventory.offhand.size() && remaining > 0L; i++) {
            ItemStack stack = inventory.offhand.get(i);
            if (!EconomyService.isValidCoin(stack)) continue;
            int take = (int) Math.min(remaining, stack.getCount());
            result.add(new CoinTake(i, take, true));
            remaining -= take;
        }
        return remaining == 0L ? result : null;
    }

    public static boolean collectFromShop(ServerPlayer player, ShopBlockEntity shopBlock) {
        return collectAt(player, shopBlock, shopBlock.getBlockPos(), "Shop Block");
    }

    /** Collection-point pickup is measured from the pickup block, not the Shop Block. */
    public static boolean collectFromCollectionPoint(ServerPlayer player, ShopBlockEntity shopBlock, BlockPos collectionPointPos) {
        return collectAt(player, shopBlock, collectionPointPos, "Customer Collection Point");
    }

    private static boolean collectAt(ServerPlayer player, ShopBlockEntity shopBlock, BlockPos pickupPos, String pickupName) {
        if (player.distanceToSqr(pickupPos.getX() + 0.5D, pickupPos.getY() + 0.5D, pickupPos.getZ() + 0.5D) > 64.0D) {
            return fail(player, "Stand within 8 blocks of the " + pickupName + " to collect your purchase.");
        }
        UUID customer = player.getUUID();
        List<ItemStack> goods = shopBlock.getCollection(customer);
        if (goods.isEmpty()) return fail(player, "You have no uncollected purchase at this " + pickupName + ".");
        Inventory inventory = player.getInventory();
        if (!canFitInPlayerInventory(inventory, goods)) {
            return fail(player, "Your inventory does not have enough room for the complete collection. Nothing was removed from the " + pickupName + ".");
        }
        List<ItemStack> snapshot = new ArrayList<>();
        for (ItemStack stack : inventory.items) snapshot.add(stack.copy());
        try {
            for (ItemStack stack : goods) {
                if (!insertIntoPlayerInventory(inventory, stack.copy())) throw new IllegalStateException("Inventory capacity changed.");
            }
            shopBlock.takeCollection(customer);
            inventory.setChanged();
            player.containerMenu.broadcastChanges();
            player.sendSystemMessage(Component.literal("Collected " + countItems(goods) + " purchased item(s) from the " + pickupName + "."));
            return true;
        } catch (RuntimeException exception) {
            for (int i = 0; i < snapshot.size(); i++) inventory.items.set(i, snapshot.get(i).copy());
            inventory.setChanged();
            player.containerMenu.broadcastChanges();
            return fail(player, "Collection cancelled and rolled back: " + safeMessage(exception));
        }
    }

    public static boolean canFitInPlayerInventory(Inventory inventory, List<ItemStack> goods) {
        NonNullList<ItemStack> simulated = NonNullList.withSize(inventory.items.size(), ItemStack.EMPTY);
        for (int i = 0; i < inventory.items.size(); i++) simulated.set(i, inventory.items.get(i).copy());
        for (ItemStack stack : goods) if (!insertInto(simulated, stack.copy())) return false;
        return true;
    }

    private static boolean insertIntoPlayerInventory(Inventory inventory, ItemStack stack) {
        return insertInto(inventory.items, stack);
    }

    private static boolean insertInto(NonNullList<ItemStack> slots, ItemStack stack) {
        int remaining = stack.getCount();
        for (int i = 0; i < slots.size() && remaining > 0; i++) {
            ItemStack existing = slots.get(i);
            if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, stack)) continue;
            int moved = Math.min(remaining, existing.getMaxStackSize() - existing.getCount());
            if (moved > 0) {
                existing.grow(moved);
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

    private static long countItems(List<ItemStack> stacks) {
        long count = 0L;
        for (ItemStack stack : stacks) count += stack.getCount();
        return count;
    }

    private static boolean fail(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal(message));
        return false;
    }

    private static String safeMessage(RuntimeException exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? "unexpected transaction error" : message;
    }
}
