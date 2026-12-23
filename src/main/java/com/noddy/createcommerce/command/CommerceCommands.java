package com.noddy.createcommerce.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.noddy.createcommerce.blockentity.DisplayTableBlockEntity;
import com.noddy.createcommerce.blockentity.ShopBlockEntity;
import com.noddy.createcommerce.economy.EconomySavedData;
import com.noddy.createcommerce.economy.EconomyService;
import com.noddy.createcommerce.land.ShopRecord;
import com.noddy.createcommerce.land.ShopSavedData;
import com.noddy.createcommerce.retail.ShoppingCartService;
import com.noddy.createcommerce.retail.CheckoutService;
import com.noddy.createcommerce.retail.SalesSavedData;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid = "create_commerce", bus = EventBusSubscriber.Bus.GAME)
public final class CommerceCommands {
    private CommerceCommands() { }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("commerce")
                .then(Commands.literal("price")
                        .then(Commands.argument("amount", LongArgumentType.longArg(1L, 1_000_000_000L))
                                .executes(context -> setDisplayPrice(context.getSource().getPlayerOrException(),
                                        LongArgumentType.getLong(context, "amount")))))
                .then(Commands.literal("rate")
                        .executes(context -> showExchangeRate(context.getSource().getPlayerOrException())))
                .then(Commands.literal("balance")
                        .executes(context -> showBalance(context.getSource().getPlayerOrException())))
                .then(Commands.literal("cap")
                        .executes(context -> showCoinSupply(context.getSource().getPlayerOrException())))
                .then(Commands.literal("checkout")
                        .executes(context -> checkout(context.getSource().getPlayerOrException())))
                .then(Commands.literal("collect")
                        .executes(context -> collectPurchase(context.getSource().getPlayerOrException())))
                .then(Commands.literal("payments")
                        .executes(context -> openShopPayments(context.getSource().getPlayerOrException())))
                .then(Commands.literal("sales")
                        .executes(context -> showShopSales(context.getSource().getPlayerOrException())))
                .then(Commands.literal("cart")
                        .executes(context -> showCart(context.getSource().getPlayerOrException()))
                        .then(Commands.literal("validate")
                                .executes(context -> showCart(context.getSource().getPlayerOrException())))
                        .then(Commands.literal("clear")
                                .executes(context -> clearCart(context.getSource().getPlayerOrException())))
                        .then(Commands.literal("quantity")
                                .then(Commands.argument("line", IntegerArgumentType.integer(1, 54))
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 9_999))
                                                .executes(context -> setCartQuantity(
                                                        context.getSource().getPlayerOrException(),
                                                        IntegerArgumentType.getInteger(context, "line"),
                                                        IntegerArgumentType.getInteger(context, "amount"))))))
                        // More discoverable aliases for the same persistent cart mutation operations.
                        .then(Commands.literal("set")
                                .then(Commands.argument("line", IntegerArgumentType.integer(1, 54))
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 9_999))
                                                .executes(context -> setCartQuantity(
                                                        context.getSource().getPlayerOrException(),
                                                        IntegerArgumentType.getInteger(context, "line"),
                                                        IntegerArgumentType.getInteger(context, "amount"))))))
                        .then(Commands.literal("qty")
                                .then(Commands.argument("line", IntegerArgumentType.integer(1, 54))
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 9_999))
                                                .executes(context -> setCartQuantity(
                                                        context.getSource().getPlayerOrException(),
                                                        IntegerArgumentType.getInteger(context, "line"),
                                                        IntegerArgumentType.getInteger(context, "amount"))))))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("line", IntegerArgumentType.integer(1, 54))
                                        .executes(context -> removeCartLine(context.getSource().getPlayerOrException(),
                                                IntegerArgumentType.getInteger(context, "line")))))
                        .then(Commands.literal("delete")
                                .then(Commands.argument("line", IntegerArgumentType.integer(1, 54))
                                        .executes(context -> removeCartLine(context.getSource().getPlayerOrException(),
                                                IntegerArgumentType.getInteger(context, "line")))))
                        .then(Commands.literal("refresh")
                                .then(Commands.argument("line", IntegerArgumentType.integer(1, 54))
                                        .executes(context -> refreshCartLine(context.getSource().getPlayerOrException(),
                                                IntegerArgumentType.getInteger(context, "line"))))))
                .then(Commands.literal("admin").requires(source -> source.hasPermission(2))
                        .then(Commands.literal("rate")
                                .then(Commands.argument("coins_per_alloy", LongArgumentType.longArg(
                                        EconomySavedData.MIN_RATE, EconomySavedData.MAX_RATE))
                                        .executes(context -> setExchangeRate(context.getSource().getPlayerOrException(),
                                                LongArgumentType.getLong(context, "coins_per_alloy")))))
                        .then(Commands.literal("coins-per-member")
                                .then(Commands.argument("amount", LongArgumentType.longArg(
                                        EconomySavedData.MIN_COINS_PER_MEMBER, EconomySavedData.MAX_COINS_PER_MEMBER))
                                        .executes(context -> setCoinsPerMember(context.getSource().getPlayerOrException(),
                                                LongArgumentType.getLong(context, "amount")))))
                        .then(Commands.literal("minted")
                                .then(Commands.literal("set")
                                        .then(Commands.argument("amount", LongArgumentType.longArg(0L, Long.MAX_VALUE))
                                                .executes(context -> setMintedSupply(context.getSource().getPlayerOrException(),
                                                        LongArgumentType.getLong(context, "amount"))))))
                        .then(Commands.literal("members")
                                .executes(context -> showMemberCount(context.getSource().getPlayerOrException())))
                        .then(Commands.literal("log")
                                .executes(context -> showExchangeLog(context.getSource().getPlayerOrException())))));
    }

    private static int setDisplayPrice(ServerPlayer player, long amount) {
        HitResult hit = player.pick(8.0D, 0.0F, false);
        if (!(hit instanceof BlockHitResult blockHit)) {
            player.sendSystemMessage(Component.literal("Look directly at a Display Table within 8 blocks, then run /commerce price <amount>."));
            return 0;
        }
        if (!(player.serverLevel().getBlockEntity(blockHit.getBlockPos()) instanceof DisplayTableBlockEntity display)) {
            player.sendSystemMessage(Component.literal("You are not looking at a Display Table."));
            return 0;
        }
        ShopRecord shop = ShopSavedData.get(player.serverLevel())
                .getShopContainingXZ(player.serverLevel().dimension().location(), blockHit.getBlockPos().getX(), blockHit.getBlockPos().getZ())
                .orElse(null);
        if (shop == null || !shop.owner().equals(player.getUUID())) {
            player.sendSystemMessage(Component.literal("Only the owner of this registered shop can set this Display Table's price."));
            return 0;
        }
        if (display.getDisplayedItem().isEmpty()) {
            player.sendSystemMessage(Component.literal("Set a representative product on the Display Table before setting its price."));
            return 0;
        }
        display.setPriceUnits(amount);
        player.sendSystemMessage(Component.literal("Display price set to " + amount + " Commerce Coins per item."));
        return 1;
    }

    private static int showExchangeRate(ServerPlayer player) {
        EconomyService.showRate(player);
        return 1;
    }

    private static int showBalance(ServerPlayer player) {
        long coins = EconomyService.countCoins(player);
        player.sendSystemMessage(Component.literal("You are carrying " + coins + " Commerce Coins. Currency is physical; this is not a bank or virtual wallet."));
        return 1;
    }

    private static int showCoinSupply(ServerPlayer player) {
        EconomyService.showSupply(player);
        return 1;
    }

    private static int setCoinsPerMember(ServerPlayer player, long amount) {
        EconomySavedData data = EconomySavedData.get(player.serverLevel());
        if (!data.setCoinsPerMember(amount)) {
            player.sendSystemMessage(Component.literal("Coin allowance per member must be between "
                    + EconomySavedData.MIN_COINS_PER_MEMBER + " and " + EconomySavedData.MAX_COINS_PER_MEMBER + "."));
            return 0;
        }
        player.sendSystemMessage(Component.literal("World coin cap updated: " + data.getMemberCount()
                + " known member(s) × " + amount + " Coins = " + data.getWorldCoinCap()
                + " maximum cumulative Coins issued. Existing Coins are not removed."));
        return 1;
    }

    private static int setMintedSupply(ServerPlayer player, long amount) {
        EconomySavedData data = EconomySavedData.get(player.serverLevel());
        if (!data.setTotalCoinsMinted(amount)) return 0;
        player.sendSystemMessage(Component.literal("Cumulative minted supply reconciled to " + amount
                + ". Current world cap: " + data.getWorldCoinCap() + ". Remaining capacity: " + data.getRemainingCoinSupply() + "."));
        return 1;
    }

    private static int showMemberCount(ServerPlayer player) {
        EconomySavedData data = EconomySavedData.get(player.serverLevel());
        player.sendSystemMessage(Component.literal("Known server members (online and offline): " + data.getMemberCount()
                + ". The member registry is persistent; logging out does not reduce the currency cap."));
        return 1;
    }

    private static int setExchangeRate(ServerPlayer player, long amount) {
        EconomySavedData data = EconomySavedData.get(player.serverLevel());
        if (!data.setCoinsPerAlloy(amount)) {
            player.sendSystemMessage(Component.literal("Exchange rate must be between " + EconomySavedData.MIN_RATE
                    + " and " + EconomySavedData.MAX_RATE + " Commerce Coins per Civium Alloy."));
            return 0;
        }
        player.sendSystemMessage(Component.literal("Server-wide exchange rate saved: 1 Civium Alloy = " + amount + " Commerce Coins."));
        return 1;
    }

    private static int showExchangeLog(ServerPlayer player) {
        var records = EconomySavedData.get(player.serverLevel()).getRecentRecords(10);
        player.sendSystemMessage(Component.literal("===== Recent Civium exchange records ====="));
        if (records.isEmpty()) {
            player.sendSystemMessage(Component.literal("No exchange transactions recorded yet."));
            return 1;
        }
        for (var record : records) {
            player.sendSystemMessage(Component.literal(record.playerId().toString().substring(0, 8)
                    + " exchanged " + record.alloyCount() + " Alloy for " + record.coinsIssued()
                    + " Coins at " + record.dimension() + " " + record.displayPos().toShortString()
                    + " (game time " + record.gameTime() + ")."));
        }
        return 1;
    }

    private static int showCart(ServerPlayer player) {
        ShoppingCartService.sendSummary(player);
        return 1;
    }

    private static int clearCart(ServerPlayer player) {
        ShoppingCartService.clear(player);
        return 1;
    }

    private static int setCartQuantity(ServerPlayer player, int line, int amount) {
        return ShoppingCartService.setQuantity(player, line, amount) ? 1 : 0;
    }

    private static int removeCartLine(ServerPlayer player, int line) {
        return ShoppingCartService.removeLine(player, line) ? 1 : 0;
    }

    private static int refreshCartLine(ServerPlayer player, int line) {
        return ShoppingCartService.refreshLine(player, line) ? 1 : 0;
    }
    private static int checkout(ServerPlayer player) {
        return CheckoutService.checkout(player) ? 1 : 0;
    }

    private static ShopBlockEntity lookedAtShopBlock(ServerPlayer player) {
        HitResult hit = player.pick(8.0D, 0.0F, false);
        if (!(hit instanceof BlockHitResult blockHit)) return null;
        if (!(player.serverLevel().getBlockEntity(blockHit.getBlockPos()) instanceof ShopBlockEntity shopBlock)) return null;
        return shopBlock;
    }

    private static int collectPurchase(ServerPlayer player) {
        ShopBlockEntity shopBlock = lookedAtShopBlock(player);
        if (shopBlock == null) {
            player.sendSystemMessage(Component.literal("Look directly at the Shop Block holding your purchase collection, within 8 blocks, then run /commerce collect."));
            return 0;
        }
        return CheckoutService.collectFromShop(player, shopBlock) ? 1 : 0;
    }

    private static int openShopPayments(ServerPlayer player) {
        HitResult hit = player.pick(8.0D, 0.0F, false);
        if (!(hit instanceof BlockHitResult blockHit)
                || !(player.serverLevel().getBlockEntity(blockHit.getBlockPos()) instanceof ShopBlockEntity shopBlock)) {
            player.sendSystemMessage(Component.literal("Look directly at your Shop Block within 8 blocks, then run /commerce payments."));
            return 0;
        }
        ShopRecord shop = ShopSavedData.get(player.serverLevel())
                .getShopAtBlock(player.serverLevel().dimension().location(), blockHit.getBlockPos()).orElse(null);
        if (shop == null || !shop.owner().equals(player.getUUID())) {
            player.sendSystemMessage(Component.literal("Only this shop's owner can access its payment output."));
            return 0;
        }
        player.openMenu(shopBlock);
        return 1;
    }

    private static int showShopSales(ServerPlayer player) {
        HitResult hit = player.pick(8.0D, 0.0F, false);
        if (!(hit instanceof BlockHitResult blockHit)) {
            player.sendSystemMessage(Component.literal("Look directly at your Shop Block within 8 blocks, then run /commerce sales."));
            return 0;
        }
        ShopRecord shop = ShopSavedData.get(player.serverLevel())
                .getShopAtBlock(player.serverLevel().dimension().location(), blockHit.getBlockPos()).orElse(null);
        if (shop == null || !shop.owner().equals(player.getUUID())) {
            player.sendSystemMessage(Component.literal("Only the owner of a registered Shop Block can view its sales."));
            return 0;
        }
        var records = SalesSavedData.get(player.serverLevel()).getRecentForShop(shop.id(), 10);
        player.sendSystemMessage(Component.literal("===== Recent Sales: " + shop.name() + " ====="));
        if (records.isEmpty()) {
            player.sendSystemMessage(Component.literal("No completed sales have been recorded for this shop."));
            return 1;
        }
        for (var record : records) {
            player.sendSystemMessage(Component.literal(record.totalCoins() + " Commerce Coins | "
                    + record.itemCount() + " item(s) across " + record.distinctLines() + " product line(s) | "
                    + "Customer " + record.customerId().toString().substring(0, 8)
                    + " | Game time " + record.gameTime()));
        }
        return 1;
    }

}
