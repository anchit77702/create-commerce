package com.noddy.createcommerce;

import com.noddy.createcommerce.registry.ModBlocks;
import com.noddy.createcommerce.registry.ModItems;
import com.noddy.createcommerce.blockentity.ModBlockEntities;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

@Mod(CreateCommerce.MOD_ID)
public final class CreateCommerce {
    public static final String MOD_ID = "create_commerce";

    public CreateCommerce(IEventBus modEventBus, ModContainer modContainer) {
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlocks.ITEMS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
        modEventBus.addListener(ModBlockEntities::registerCapabilities);
        modEventBus.addListener(this::addCreativeTabContents);
    }

    private void addCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.INGREDIENTS)) {
            event.accept(ModItems.CIVIUM_ALLOY);
            event.accept(ModItems.CIVIUM_NUGGET);
            event.accept(ModItems.COMMERCE_COIN);
            event.accept(ModItems.SHOP_MANAGEMENT_TOOL);
        }

        if (event.getTabKey().equals(CreativeModeTabs.FUNCTIONAL_BLOCKS)) {
            event.accept(ModBlocks.CIVIUM_ORE_ITEM);
            event.accept(ModBlocks.LAND_SURVEYOR_ITEM);
            event.accept(ModBlocks.LAND_NORMALISER_ITEM);
            event.accept(ModBlocks.SHOP_BLOCK_ITEM);
            event.accept(ModBlocks.DISPLAY_TABLE_ITEM);
            event.accept(ModBlocks.CIVIUM_CHEST_ITEM);
            event.accept(ModBlocks.CURRENCY_EXCHANGE_DISPLAY_ITEM);
            event.accept(ModBlocks.CUSTOMER_COLLECTION_POINT_ITEM);
        }
    }
}
