package com.noddy.createcommerce.event;

import com.noddy.createcommerce.CreateCommerce;
import com.noddy.createcommerce.land.LandPlot;
import com.noddy.createcommerce.land.LandSavedData;
import com.noddy.createcommerce.land.ShopSavedData;
import com.noddy.createcommerce.land.ShopRecord;
import com.noddy.createcommerce.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

@EventBusSubscriber(modid = CreateCommerce.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class LandProtectionEvents {
    private LandProtectionEvents() { }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (deny(event.getLevel(), event.getPos(), event.getPlayer())) {
            event.setCanceled(true);
            return;
        }
        if (!event.isCanceled() && event.getLevel() instanceof ServerLevel level) {
            ShopSavedData shopData = ShopSavedData.get(level);
            if (event.getState().is(ModBlocks.SHOP_BLOCK.get())) {
                ShopRecord shop = shopData.getShopAtBlock(level.dimension().location(), event.getPos()).orElse(null);
                if (shop != null && shopData.hasInfrastructureForShop(shop.id())) {
                    event.setCanceled(true);
                    if (event.getPlayer() instanceof ServerPlayer player) {
                        player.sendSystemMessage(Component.literal(
                                "Remove all Display Tables and Civium Chests from this shop before breaking its Shop Block. This prevents stock or display samples becoming stranded."));
                    }
                    return;
                }
                // Once the shop's fixtures are removed, breaking its physical Shop Block deregisters it.
                shopData.removeShopAtBlock(level.dimension().location(), event.getPos());
            }
        }
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player player && deny(event.getLevel(), event.getPos(), player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (deny(event.getLevel(), event.getPos(), event.getEntity())) {
            event.setCanceled(true);
        }
    }

    private static boolean deny(LevelAccessor levelAccessor, BlockPos pos, Player player) {
        if (!(levelAccessor instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        if (serverPlayer.hasPermissions(2)) {
            return false;
        }

        LandPlot plot = LandSavedData.get(level)
                .getPlotAt(level.dimension().location(), pos.getX(), pos.getZ())
                .orElse(null);
        if (plot == null || plot.owner().equals(serverPlayer.getUUID())) {
            return false;
        }

        serverPlayer.sendSystemMessage(Component.literal("This area is registered as another player's Shop Land."));
        return true;
    }
}
