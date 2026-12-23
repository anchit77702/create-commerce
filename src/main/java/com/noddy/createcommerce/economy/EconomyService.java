package com.noddy.createcommerce.economy;

import com.noddy.createcommerce.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Server-side, inventory-backed Civium-to-Commerce-Coin conversion with a persistent world issuance cap. */
public final class EconomyService {
    private static final Map<UUID, PendingExchange> PENDING = new HashMap<>();
    private static final long CONFIRM_WINDOW_TICKS = 200L;

    private record PendingExchange(ResourceLocation dimension, BlockPos displayPos, long rate, long expiresAt) { }

    private EconomyService() { }

    public static void showRate(ServerPlayer player) {
        EconomySavedData economy = EconomySavedData.get(player.serverLevel());
        player.sendSystemMessage(Component.literal("World exchange rate: 1 Civium Alloy = " + economy.getCoinsPerAlloy()
                + " Commerce Coins. World issuance: " + economy.getTotalCoinsMinted() + "/" + economy.getWorldCoinCap()
                + " Coins; " + economy.getRemainingCoinSupply() + " remain. The cap is " + economy.getCoinsPerMember()
                + " Coins per known server member (" + economy.getMemberCount() + " member(s), online or offline)."));
        player.sendSystemMessage(Component.literal("To exchange, hold Alloy in your main hand, click once to preview, then click this same ATM again within 10 seconds to confirm."));
    }

    public static void showSupply(ServerPlayer player) {
        EconomySavedData economy = EconomySavedData.get(player.serverLevel());
        player.sendSystemMessage(Component.literal("===== World Commerce Coin Supply ====="));
        player.sendSystemMessage(Component.literal("Known members (online + offline): " + economy.getMemberCount()));
        player.sendSystemMessage(Component.literal("Coin allowance per member: " + economy.getCoinsPerMember()));
        player.sendSystemMessage(Component.literal("Maximum world issuance: " + economy.getWorldCoinCap()));
        player.sendSystemMessage(Component.literal("Coins minted to date: " + economy.getTotalCoinsMinted()));
        player.sendSystemMessage(Component.literal("Remaining minting capacity: " + economy.getRemainingCoinSupply()));
        player.sendSystemMessage(Component.literal("Exchange ATMs registered: " + economy.getExchangeStations().size()));
        player.sendSystemMessage(Component.literal("The cap tracks cumulative coins issued, so lost coins do not restore minting capacity."));
    }

    /** First click previews the rate and remaining global capacity; second click confirms. */
    public static boolean requestExchange(ServerPlayer player, ItemStack input, BlockPos displayPos) {
        EconomySavedData economy = EconomySavedData.get(player.serverLevel());
        ResourceLocation dimension = player.serverLevel().dimension().location();
        if (!economy.isExchangeStationAt(dimension, displayPos)) {
            PENDING.remove(player.getUUID());
            player.sendSystemMessage(Component.literal("This Exchange ATM is not registered. It may be outside an available exchange area."));
            return false;
        }
        if (input.isEmpty() || !input.is(ModItems.CIVIUM_ALLOY.get())) {
            PENDING.remove(player.getUUID());
            player.sendSystemMessage(Component.literal("Hold Civium Alloy in your main hand to exchange it."));
            return false;
        }

        long currentRate = economy.getCoinsPerAlloy();
        long remaining = economy.getRemainingCoinSupply();
        if (remaining < currentRate) {
            PENDING.remove(player.getUUID());
            player.sendSystemMessage(Component.literal("World Commerce Coin limit reached (or fewer than " + currentRate
                    + " Coins remain). No Alloy can be exchanged until the world cap increases."));
            return false;
        }

        long now = player.serverLevel().getGameTime();
        PendingExchange pending = PENDING.get(player.getUUID());
        if (pending == null || now > pending.expiresAt() || !pending.dimension().equals(dimension)
                || !pending.displayPos().equals(displayPos) || pending.rate() != currentRate) {
            PENDING.put(player.getUUID(), new PendingExchange(dimension, displayPos.immutable(), currentRate,
                    now + CONFIRM_WINDOW_TICKS));
            player.sendSystemMessage(Component.literal("Exchange preview: 1 Civium Alloy → " + currentRate
                    + " Commerce Coins. World capacity remaining: " + remaining + ". Right-click this same ATM again within 10 seconds to confirm. Nothing consumed yet."));
            return false;
        }
        PENDING.remove(player.getUUID());
        return exchangeOne(player, input, displayPos, currentRate);
    }

    /** Exchanges exactly one Alloy and only if the full configured output fits below the global issuance ceiling. */
    private static boolean exchangeOne(ServerPlayer player, ItemStack input, BlockPos displayPos, long rate) {
        if (input.isEmpty() || !input.is(ModItems.CIVIUM_ALLOY.get())) {
            player.sendSystemMessage(Component.literal("Hold Civium Alloy in your main hand to exchange it."));
            return false;
        }
        EconomySavedData economy = EconomySavedData.get(player.serverLevel());
        if (economy.getRemainingCoinSupply() < rate) {
            player.sendSystemMessage(Component.literal("The world coin cap was reached before confirmation. No Alloy was consumed."));
            return false;
        }
        Inventory inventory = player.getInventory();
        int handSlot = inventory.selected;
        if (handSlot < 0 || handSlot >= inventory.items.size()) {
            player.sendSystemMessage(Component.literal("For safety, hold Civium Alloy in your main hand."));
            return false;
        }
        ItemStack heldAlloy = inventory.getItem(handSlot);
        if (heldAlloy.isEmpty() || !heldAlloy.is(ModItems.CIVIUM_ALLOY.get())) {
            player.sendSystemMessage(Component.literal("For safety, hold Civium Alloy in your main hand."));
            return false;
        }
        if (availableCoinCapacity(inventory, handSlot) < rate) {
            player.sendSystemMessage(Component.literal("Not enough inventory space for " + rate
                    + " Commerce Coins. Free space; no Civium Alloy was consumed."));
            return false;
        }

        List<ItemStack> before = new ArrayList<>();
        for (int slot = 0; slot < inventory.items.size(); slot++) before.add(inventory.items.get(slot).copy());
        heldAlloy.shrink(1);
        long remaining = insertCoins(inventory, rate);
        if (remaining != 0L) {
            restoreInventory(inventory, before);
            player.containerMenu.broadcastChanges();
            player.sendSystemMessage(Component.literal("Exchange cancelled because the complete output could not fit. No Alloy was consumed."));
            return false;
        }

        boolean recorded = economy.recordExchange(player.getUUID(), 1, rate, player.serverLevel().getGameTime(),
                player.serverLevel().dimension().location(), displayPos);
        if (!recorded) {
            restoreInventory(inventory, before);
            player.containerMenu.broadcastChanges();
            player.sendSystemMessage(Component.literal("Exchange cancelled: the world-wide coin cap no longer has room. No Alloy was consumed."));
            return false;
        }
        inventory.setChanged();
        player.containerMenu.broadcastChanges();
        player.sendSystemMessage(Component.literal("Exchanged 1 Civium Alloy for " + rate + " Commerce Coins. World capacity remaining: "
                + economy.getRemainingCoinSupply() + "."));
        return true;
    }

    private static void restoreInventory(Inventory inventory, List<ItemStack> before) {
        for (int slot = 0; slot < before.size(); slot++) inventory.setItem(slot, before.get(slot));
        inventory.setChanged();
    }

    private static long availableCoinCapacity(Inventory inventory, int inputSlot) {
        long capacity = 0L;
        for (int slot = 0; slot < inventory.items.size(); slot++) {
            ItemStack current = inventory.items.get(slot);
            if (slot == inputSlot && current.is(ModItems.CIVIUM_ALLOY.get()) && current.getCount() == 1) {
                capacity += 64L;
                continue;
            }
            if (current.isEmpty()) capacity += 64L;
            else if (isValidCoin(current)) capacity += Math.max(0, current.getMaxStackSize() - current.getCount());
        }
        return capacity;
    }

    private static long insertCoins(Inventory inventory, long amount) {
        long remaining = amount;
        for (int slot = 0; slot < inventory.items.size() && remaining > 0L; slot++) {
            ItemStack current = inventory.items.get(slot);
            if (!isValidCoin(current) || current.getCount() >= current.getMaxStackSize()) continue;
            int moved = (int) Math.min(remaining, current.getMaxStackSize() - current.getCount());
            current.grow(moved);
            remaining -= moved;
        }
        for (int slot = 0; slot < inventory.items.size() && remaining > 0L; slot++) {
            if (!inventory.items.get(slot).isEmpty()) continue;
            int moved = (int) Math.min(remaining, 64L);
            inventory.setItem(slot, new ItemStack(ModItems.COMMERCE_COIN.get(), moved));
            remaining -= moved;
        }
        return remaining;
    }

    public static boolean isValidCoin(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ModItems.COMMERCE_COIN.get())
                && ItemStack.isSameItemSameComponents(stack, new ItemStack(ModItems.COMMERCE_COIN.get()));
    }

    public static long countCoins(ServerPlayer player) {
        long total = 0L;
        for (ItemStack stack : player.getInventory().items) if (isValidCoin(stack)) total += stack.getCount();
        for (ItemStack stack : player.getInventory().offhand) if (isValidCoin(stack)) total += stack.getCount();
        return total;
    }
}
