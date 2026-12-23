package com.noddy.createcommerce.item;

import com.noddy.createcommerce.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Handles land payments in Civium Nugget-equivalent value.
 * One Civium Alloy is accepted as exactly nine Nuggets, matching the alloy-to-nugget recipe.
 */
public final class CiviumNuggetInventory {
    public static final int NUGGETS_PER_ALLOY = 9;

    private CiviumNuggetInventory() { }

    /** Counts the nugget-equivalent value in the player's main inventory and offhand. */
    public static long count(ServerPlayer player) {
        long nuggets = countItem(player, ModItems.CIVIUM_NUGGET.get());
        long alloys = countItem(player, ModItems.CIVIUM_ALLOY.get());
        return nuggets + alloys * NUGGETS_PER_ALLOY;
    }

    /**
     * Removes exactly {@code amount} nugget-equivalent value, or changes nothing if
     * the player cannot cover it. Alloys are preferred in groups of nine; if one
     * extra Alloy is required, the exact change is returned as Civium Nuggets.
     * This must be called on the server thread.
     */
    public static boolean consume(ServerPlayer player, long amount) {
        if (amount < 0L) return false;

        long availableNuggets = countItem(player, ModItems.CIVIUM_NUGGET.get());
        long availableAlloys = countItem(player, ModItems.CIVIUM_ALLOY.get());
        if (availableNuggets + availableAlloys * NUGGETS_PER_ALLOY < amount) {
            return false;
        }

        long alloysToConsume = Math.min(availableAlloys, amount / NUGGETS_PER_ALLOY);
        long nuggetsToConsume = amount - alloysToConsume * NUGGETS_PER_ALLOY;
        long change = 0L;

        if (nuggetsToConsume > availableNuggets) {
            if (alloysToConsume >= availableAlloys) return false;
            alloysToConsume++;
            change = alloysToConsume * NUGGETS_PER_ALLOY - amount;
            nuggetsToConsume = 0L;
        }

        consumeItem(player, ModItems.CIVIUM_ALLOY.get(), alloysToConsume);
        consumeItem(player, ModItems.CIVIUM_NUGGET.get(), nuggetsToConsume);

        if (change > 0L) {
            ItemStack changeStack = new ItemStack(ModItems.CIVIUM_NUGGET.get(), (int) change);
            if (!player.getInventory().add(changeStack)) {
                player.drop(changeStack, false);
            }
        }
        return true;
    }

    private static long countItem(ServerPlayer player, Item item) {
        long total = 0L;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(item)) total += stack.getCount();
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    private static void consumeItem(ServerPlayer player, Item item, long amount) {
        long remaining = amount;
        for (ItemStack stack : player.getInventory().items) {
            if (remaining <= 0L) break;
            if (!stack.is(item)) continue;
            int removed = (int) Math.min(remaining, (long) stack.getCount());
            stack.shrink(removed);
            remaining -= removed;
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (remaining <= 0L) break;
            if (!stack.is(item)) continue;
            int removed = (int) Math.min(remaining, (long) stack.getCount());
            stack.shrink(removed);
            remaining -= removed;
        }
    }
}
