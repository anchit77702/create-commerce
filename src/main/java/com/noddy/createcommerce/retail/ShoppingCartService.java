package com.noddy.createcommerce.retail;

import com.noddy.createcommerce.blockentity.DisplayTableBlockEntity;
import com.noddy.createcommerce.land.ShopRecord;
import com.noddy.createcommerce.land.ShopSavedData;
import com.noddy.createcommerce.land.ShoppingSavedData;
import com.noddy.createcommerce.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

/** Server-authoritative shopping session, cart and clipboard operations. */
public final class ShoppingCartService {
    private ShoppingCartService() { }

    public static void enterShop(ServerPlayer player, ShopRecord shop) {
        if (!shop.boundaryConfigured()) {
            player.sendSystemMessage(Component.literal("This shop has not finished configuring its operating boundary."));
            return;
        }
        ShoppingSavedData data = ShoppingSavedData.get(player.serverLevel());
        ShoppingSavedData.ShoppingSession current = data.getSession(player.getUUID()).orElse(null);
        if (current != null && (!current.shopId().equals(shop.id()) || !current.dimension().equals(shop.dimension()))) {
            player.sendSystemMessage(Component.literal("You already have an active Shopping Clipboard for "
                    + current.shopName() + ". Use /commerce cart clear before entering another shop."));
            return;
        }
        if (current == null) {
            current = data.createSession(player.getUUID(), shop, player.serverLevel().getGameTime());
            player.sendSystemMessage(Component.literal("Shopping session started for " + shop.name() + ". Prices are locked when you add a product."));
        } else {
            player.sendSystemMessage(Component.literal("Resumed your Shopping Clipboard for " + shop.name() + "."));
        }
        ensureClipboard(player);
        sendSummary(player);
    }

    public static void reviewAtShop(ServerPlayer player, ShopRecord shop) {
        ShoppingSavedData.ShoppingSession session = ShoppingSavedData.get(player.serverLevel()).getSession(player.getUUID()).orElse(null);
        if (session == null) {
            enterShop(player, shop);
            return;
        }
        if (!session.shopId().equals(shop.id()) || !session.dimension().equals(shop.dimension())) {
            player.sendSystemMessage(Component.literal("This clipboard belongs to " + session.shopName()
                    + ". A shopping session cannot be used at another shop."));
            return;
        }
        sendSummary(player);
        player.sendSystemMessage(Component.literal("Ready to purchase? Run /commerce checkout. Completed goods are stored in your personal Shop Block collection."));
    }

    public static void addCurrentDisplay(ServerPlayer player, DisplayTableBlockEntity display, BlockPos displayPos, int amount) {
        ServerLevel level = player.serverLevel();
        ShopRecord shop = ShopSavedData.get(level)
                .getShopContainingXZ(level.dimension().location(), displayPos.getX(), displayPos.getZ()).orElse(null);
        if (shop == null || !shop.boundaryConfigured()) {
            player.sendSystemMessage(Component.literal("This Display Table is not inside a configured shop."));
            return;
        }
        ShoppingSavedData data = ShoppingSavedData.get(player.serverLevel());
        ShoppingSavedData.ShoppingSession session = data.getSession(player.getUUID()).orElse(null);
        if (session == null) {
            player.sendSystemMessage(Component.literal("First right-click this shop's Shop Block to receive a Shopping Clipboard."));
            return;
        }
        if (!session.shopId().equals(shop.id()) || !session.dimension().equals(shop.dimension())) {
            player.sendSystemMessage(Component.literal("This Display Table belongs to a different shop than your Shopping Clipboard."));
            return;
        }
        ItemStack product = display.getDisplayedItem();
        long price = display.getPriceUnits();
        if (product.isEmpty()) {
            player.sendSystemMessage(Component.literal("This Display Table has no configured product."));
            return;
        }
        if (price <= 0L) {
            player.sendSystemMessage(Component.literal("This product has no price yet. Ask the shop owner to set one."));
            return;
        }
        ShoppingSavedData.AddResult result = data.addProduct(player.getUUID(), displayPos, product, amount, price);
        switch (result) {
            case NO_SESSION -> player.sendSystemMessage(Component.literal("No active shopping session. Visit the Shop Block first."));
            case INVALID_PRODUCT -> player.sendSystemMessage(Component.literal("This listing is not ready to be added."));
            case LINE_LIMIT -> player.sendSystemMessage(Component.literal("Your Shopping Clipboard is full (maximum 54 product lines)."));
            case QUANTITY_LIMIT -> player.sendSystemMessage(Component.literal("The maximum quantity for one product line is 9,999."));
            case ADDED -> {
                player.sendSystemMessage(Component.literal("Added " + amount + " × " + product.getHoverName().getString()
                        + " to your Shopping Clipboard. The first-added unit price remains locked for this line."));
                sendSummary(player);
            }
        }
    }

    public static void ensureClipboard(ServerPlayer player) {
        boolean found = player.getInventory().items.stream().anyMatch(stack -> stack.is(ModItems.SHOPPING_CLIPBOARD.get()))
                || player.getInventory().offhand.stream().anyMatch(stack -> stack.is(ModItems.SHOPPING_CLIPBOARD.get()));
        if (found) return;
        ItemStack clipboard = new ItemStack(ModItems.SHOPPING_CLIPBOARD.get());
        if (!player.getInventory().add(clipboard)) player.drop(clipboard, false);
    }

    public static void sendSummary(ServerPlayer player) {
        ShoppingSavedData.ShoppingSession session = ShoppingSavedData.get(player.serverLevel()).getSession(player.getUUID()).orElse(null);
        if (session == null) {
            player.sendSystemMessage(Component.literal("You have no active Shopping Clipboard. Visit a Shop Block to start shopping."));
            return;
        }
        List<ShoppingSavedData.CartLine> lines = session.lines();
        player.sendSystemMessage(Component.literal("===== Shopping Clipboard: " + session.shopName() + " ====="));
        if (lines.isEmpty()) {
            player.sendSystemMessage(Component.literal("Your clipboard is empty. Right-click a Display Table to add one item; Shift-right-click adds one full stack."));
            return;
        }
        long total = 0L;
        for (int i = 0; i < lines.size(); i++) {
            ShoppingSavedData.CartLine line = lines.get(i);
            long lineTotal = line.lineTotal();
            total = Math.addExact(total, lineTotal);
            String availability = availability(player, session, line);
            player.sendSystemMessage(Component.literal((i + 1) + ". " + line.product().getHoverName().getString()
                    + " × " + line.quantity() + " | " + line.lockedUnitPrice() + " each | Line: " + lineTotal
                    + " Commerce Coins | Stock: " + availability));
        }
        player.sendSystemMessage(Component.literal("Order subtotal: " + total + " Commerce Coins. Prices are locked per line."));
        player.sendSystemMessage(Component.literal("Commands: /commerce cart quantity <line> <amount>, /commerce cart remove <line>, /commerce cart refresh <line>, /commerce cart clear."));
        player.sendSystemMessage(Component.literal("Run /commerce checkout to purchase this order. A successful purchase is all-or-nothing; use /commerce collect at the Shop Block to retrieve your goods."));
    }

    private static String availability(ServerPlayer player, ShoppingSavedData.ShoppingSession session,
                                        ShoppingSavedData.CartLine line) {
        ServerLevel level = player.serverLevel();
        if (!level.dimension().location().equals(session.dimension())) return "shop is in another dimension";
        BlockPos pos = line.displayPos();
        if (!level.hasChunkAt(pos)) return "display chunk not loaded";
        ShopRecord shop = ShopSavedData.get(level).getShopById(session.shopId()).orElse(null);
        if (shop == null || !shop.containsXZ(pos.getX(), pos.getZ())) return "shop listing no longer registered";
        if (!(level.getBlockEntity(pos) instanceof DisplayTableBlockEntity display)) return "display removed";
        if (!net.minecraft.world.item.ItemStack.isSameItemSameComponents(display.getDisplayedItem(), line.product())) {
            return "listing changed; remove and re-add";
        }
        if (!display.hasValidChest(level)) return "unavailable — no loaded stock chest";
        long stock = display.countMatchingStock(level, line.product());
        if (stock < line.quantity()) return "short by " + (line.quantity() - stock) + " (" + stock + " available)";
        return stock + " available";
    }

    public static boolean setQuantity(ServerPlayer player, int line, int quantity) {
        ShoppingSavedData data = ShoppingSavedData.get(player.serverLevel());
        ShoppingSavedData.ShoppingSession session = data.getSession(player.getUUID()).orElse(null);
        if (session == null) {
            player.sendSystemMessage(Component.literal("You have no active shopping session. Visit a Shop Block first."));
            return false;
        }
        List<ShoppingSavedData.CartLine> lines = session.lines();
        if (line < 1 || line > lines.size()) {
            player.sendSystemMessage(Component.literal("Cart line " + line + " does not exist. Your cart currently has " + lines.size() + " line(s)."));
            return false;
        }
        if (quantity < 1 || quantity > 9_999) {
            player.sendSystemMessage(Component.literal("Quantity must be between 1 and 9,999."));
            return false;
        }
        int oldQuantity = lines.get(line - 1).quantity();
        if (!data.setQuantity(player.getUUID(), line, quantity)) {
            player.sendSystemMessage(Component.literal("The cart could not update that line. No changes were made."));
            return false;
        }
        player.sendSystemMessage(Component.literal("Cart line " + line + " quantity changed from " + oldQuantity + " to " + quantity + "."));
        sendSummary(player);
        return true;
    }

    public static boolean removeLine(ServerPlayer player, int line) {
        ShoppingSavedData data = ShoppingSavedData.get(player.serverLevel());
        ShoppingSavedData.ShoppingSession session = data.getSession(player.getUUID()).orElse(null);
        if (session == null) {
            player.sendSystemMessage(Component.literal("You have no active shopping session. Visit a Shop Block first."));
            return false;
        }
        List<ShoppingSavedData.CartLine> lines = session.lines();
        if (line < 1 || line > lines.size()) {
            player.sendSystemMessage(Component.literal("Cart line " + line + " does not exist. Your cart currently has " + lines.size() + " line(s)."));
            return false;
        }
        String removedName = lines.get(line - 1).product().getHoverName().getString();
        int removedQuantity = lines.get(line - 1).quantity();
        if (!data.removeLine(player.getUUID(), line)) {
            player.sendSystemMessage(Component.literal("The cart could not remove that line. No changes were made."));
            return false;
        }
        player.sendSystemMessage(Component.literal("Removed " + removedQuantity + " × " + removedName + " from your Shopping Clipboard."));
        sendSummary(player);
        return true;
    }

    public static void clear(ServerPlayer player) {
        ShoppingSavedData.get(player.serverLevel()).clearSession(player.getUUID());
        player.sendSystemMessage(Component.literal("Shopping Clipboard cleared. You can now enter another shop."));
    }

    public static boolean refreshLine(ServerPlayer player, int oneBasedLine) {
        ShoppingSavedData data = ShoppingSavedData.get(player.serverLevel());
        ShoppingSavedData.ShoppingSession session = data.getSession(player.getUUID()).orElse(null);
        if (session == null || oneBasedLine < 1 || oneBasedLine > session.lines().size()) return false;
        ShoppingSavedData.CartLine line = session.lines().get(oneBasedLine - 1);
        ServerLevel level = player.serverLevel();
        if (!level.dimension().location().equals(session.dimension()) || !level.hasChunkAt(line.displayPos())) return false;
        ShopRecord currentShop = ShopSavedData.get(level)
                .getShopContainingXZ(level.dimension().location(), line.displayPos().getX(), line.displayPos().getZ())
                .orElse(null);
        if (currentShop == null || !currentShop.id().equals(session.shopId())) return false;
        if (!(level.getBlockEntity(line.displayPos()) instanceof DisplayTableBlockEntity display)) return false;
        ItemStack product = display.getDisplayedItem();
        if (product.isEmpty() || display.getPriceUnits() <= 0L) return false;
        boolean changed = data.refreshLine(player.getUUID(), oneBasedLine, product, display.getPriceUnits());
        if (changed) {
            player.sendSystemMessage(Component.literal("Product and locked price refreshed from the current Display Table."));
            sendSummary(player);
        } else {
            player.sendSystemMessage(Component.literal("Could not refresh that line. The original Display Table must still exist in this dimension and have a priced product."));
        }
        return changed;
    }
}
