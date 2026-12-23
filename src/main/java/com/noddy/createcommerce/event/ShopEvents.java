package com.noddy.createcommerce.event;

import com.noddy.createcommerce.CreateCommerce;
import com.noddy.createcommerce.economy.EconomySavedData;
import com.noddy.createcommerce.land.LandPlot;
import com.noddy.createcommerce.land.LandSavedData;
import com.noddy.createcommerce.land.ShopRecord;
import com.noddy.createcommerce.land.ShopSavedData;
import com.noddy.createcommerce.registry.ModBlocks;
import com.noddy.createcommerce.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;

@EventBusSubscriber(modid = CreateCommerce.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class ShopEvents {
    private ShopEvents() { }

    @SubscribeEvent
    public static void onShopBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        // Exchange ATMs are independent world infrastructure, not shop fixtures.
        if (event.getPlacedBlock().is(ModBlocks.CURRENCY_EXCHANGE_DISPLAY.get())) {
            if (!(event.getLevel() instanceof ServerLevel level)
                    || !(event.getEntity() instanceof ServerPlayer player)) {
                event.setCanceled(true);
                return;
            }
            BlockPos atmPos = event.getPos().immutable();
            EconomySavedData economy = EconomySavedData.get(level);
            if (!economy.registerExchangeStation(level.dimension().location(), atmPos)) {
                event.setCanceled(true);
                int regionX = Math.floorDiv(atmPos.getX(), EconomySavedData.EXCHANGE_REGION_SIZE);
                int regionZ = Math.floorDiv(atmPos.getZ(), EconomySavedData.EXCHANGE_REGION_SIZE);
                EconomySavedData.ExchangeStation existing = economy.findExchangeStationInRegion(level.dimension().location(), atmPos);
                String location = existing == null ? "an existing station" : existing.pos().toShortString();
                player.sendSystemMessage(Component.literal("This 1,000 x 1,000 area already has a Currency Exchange ATM at "
                        + location + " (region " + regionX + ", " + regionZ
                        + "). Only one ATM is allowed per area in each dimension."));
                return;
            }
            player.sendSystemMessage(Component.literal("Independent Currency Exchange ATM registered. It is not tied to a shop. "
                    + "World rate: 1 Civium Alloy = " + economy.getCoinsPerAlloy() + " Commerce Coins."));
            return;
        }

        if (event.getPlacedBlock().is(ModBlocks.CUSTOMER_COLLECTION_POINT.get())) {
            if (!(event.getLevel() instanceof ServerLevel level)
                    || !(event.getEntity() instanceof ServerPlayer player)) {
                event.setCanceled(true);
                return;
            }
            BlockPos pointPos = event.getPos().immutable();
            ShopSavedData shopData = ShopSavedData.get(level);
            ShopRecord shop = shopData.getShopContainingXZ(level.dimension().location(), pointPos.getX(), pointPos.getZ())
                    .filter(ShopRecord::boundaryConfigured).orElse(null);
            if (shop == null || !shop.owner().equals(player.getUUID())) {
                event.setCanceled(true);
                player.sendSystemMessage(Component.literal("A Customer Collection Point must be placed inside a configured shop boundary that you own."));
                return;
            }
            if (shopData.hasInfrastructureKindForShop(shop.id(), "customer_collection_point")) {
                event.setCanceled(true);
                player.sendSystemMessage(Component.literal("This shop already has a Customer Collection Point. Only one is allowed per shop."));
                return;
            }
            shopData.registerInfrastructure(shop, pointPos, "customer_collection_point");
            player.sendSystemMessage(Component.literal("Customer Collection Point registered. Customers can right-click it to collect their paid-for purchases."));
            return;
        }

        if (event.getPlacedBlock().is(ModBlocks.DISPLAY_TABLE.get())
                || event.getPlacedBlock().is(ModBlocks.CIVIUM_CHEST.get())) {
            if (!(event.getLevel() instanceof ServerLevel level)
                    || !(event.getEntity() instanceof ServerPlayer player)) {
                event.setCanceled(true);
                return;
            }
            BlockPos infrastructurePos = event.getPos();
            ShopRecord shop = ShopSavedData.get(level)
                    .getShopContainingXZ(level.dimension().location(), infrastructurePos.getX(), infrastructurePos.getZ())
                    .orElse(null);
            if (shop == null || !shop.boundaryConfigured() || !shop.owner().equals(player.getUUID())) {
                event.setCanceled(true);
                player.sendSystemMessage(Component.literal("Display Tables and Civium Chests must be placed inside a configured shop boundary that you own."));
            } else {
                String kind = event.getPlacedBlock().is(ModBlocks.DISPLAY_TABLE.get()) ? "display_table" : "civium_chest";
                ShopSavedData.get(level).registerInfrastructure(shop, infrastructurePos, kind);
            }
            return;
        }
        if (!event.getPlacedBlock().is(ModBlocks.SHOP_BLOCK.get())) return;
        if (!(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof ServerPlayer player)) {
            event.setCanceled(true);
            return;
        }

        BlockPos pos = event.getPos().immutable();
        LandPlot plot = LandSavedData.get(level)
                .getPlotAt(level.dimension().location(), pos.getX(), pos.getZ()).orElse(null);
        if (plot == null || !plot.owner().equals(player.getUUID())) {
            event.setCanceled(true);
            player.sendSystemMessage(Component.literal("Shop Blocks can only be placed inside private Shop Land that you own."));
            return;
        }

        ShopSavedData shopData = ShopSavedData.get(level);
        ShopRecord existingShop = shopData.getShopAtBlock(level.dimension().location(), pos).orElse(null);
        if (existingShop != null) {
            if (!existingShop.owner().equals(player.getUUID())) {
                event.setCanceled(true);
                player.sendSystemMessage(Component.literal("A different player already owns the shop registered at this position."));
                return;
            }
            player.sendSystemMessage(Component.literal("Shop Block restored. Its existing shop registration and boundary were preserved."));
            return;
        }

        shopData.registerShop(level, plot, pos);
        boolean hasTool = player.getInventory().items.stream()
                .anyMatch(stack -> stack.is(ModItems.SHOP_MANAGEMENT_TOOL.get()))
                || player.getInventory().offhand.stream()
                .anyMatch(stack -> stack.is(ModItems.SHOP_MANAGEMENT_TOOL.get()));
        if (!hasTool) {
            ItemStack tool = new ItemStack(ModItems.SHOP_MANAGEMENT_TOOL.get());
            if (!player.getInventory().add(tool)) player.drop(tool, false);
        }
        player.sendSystemMessage(Component.literal("Shop Block registered to your private land. Use the Shop Management Tool on it to define the shop boundary."));
    }
}
