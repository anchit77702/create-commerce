package com.noddy.createcommerce.registry;

import com.noddy.createcommerce.CreateCommerce;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateCommerce.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateCommerce.MOD_ID);

    public static final DeferredBlock<Block> CIVIUM_ORE = BLOCKS.register("civium_ore", () ->
            new DropExperienceBlock(
                    UniformInt.of(1, 3),
                    BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.5F, 3.0F).requiresCorrectToolForDrops()
            ));

    public static final DeferredBlock<Block> LAND_SURVEYOR = BLOCKS.register("land_surveyor", () ->
            new LandSurveyorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F).requiresCorrectToolForDrops()));

    public static final DeferredBlock<Block> LAND_NORMALISER = BLOCKS.register("land_normaliser", () ->
            new LandNormaliserBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F).requiresCorrectToolForDrops()));

    public static final DeferredBlock<Block> SHOP_BLOCK = BLOCKS.register("shop_block", () ->
            new ShopBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F, 3.0F)));

    public static final DeferredBlock<DisplayTableBlock> DISPLAY_TABLE = BLOCKS.register("display_table", () ->
            new DisplayTableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F, 3.0F)));

    public static final DeferredBlock<CiviumChestBlock> CIVIUM_CHEST = BLOCKS.register("civium_chest", () ->
            new CiviumChestBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 4.0F)));

    public static final DeferredBlock<CurrencyExchangeDisplayBlock> CURRENCY_EXCHANGE_DISPLAY = BLOCKS.register("currency_exchange_display", () ->
            new CurrencyExchangeDisplayBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5F, 3.0F)));

    public static final DeferredBlock<CustomerCollectionPointBlock> CUSTOMER_COLLECTION_POINT = BLOCKS.register("customer_collection_point", () ->
            new CustomerCollectionPointBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5F, 3.0F)));

    public static final DeferredItem<Item> CIVIUM_ORE_ITEM = ITEMS.register("civium_ore", () -> new BlockItem(CIVIUM_ORE.get(), new Item.Properties()));
    public static final DeferredItem<Item> LAND_SURVEYOR_ITEM = ITEMS.register("land_surveyor", () -> new BlockItem(LAND_SURVEYOR.get(), new Item.Properties()));
    public static final DeferredItem<Item> LAND_NORMALISER_ITEM = ITEMS.register("land_normaliser", () -> new BlockItem(LAND_NORMALISER.get(), new Item.Properties()));
    public static final DeferredItem<Item> SHOP_BLOCK_ITEM = ITEMS.register("shop_block", () -> new BlockItem(SHOP_BLOCK.get(), new Item.Properties()));
    public static final DeferredItem<Item> DISPLAY_TABLE_ITEM = ITEMS.register("display_table", () -> new BlockItem(DISPLAY_TABLE.get(), new Item.Properties()));
    public static final DeferredItem<Item> CIVIUM_CHEST_ITEM = ITEMS.register("civium_chest", () -> new BlockItem(CIVIUM_CHEST.get(), new Item.Properties()));
    public static final DeferredItem<Item> CURRENCY_EXCHANGE_DISPLAY_ITEM = ITEMS.register("currency_exchange_display", () -> new BlockItem(CURRENCY_EXCHANGE_DISPLAY.get(), new Item.Properties()));
    public static final DeferredItem<Item> CUSTOMER_COLLECTION_POINT_ITEM = ITEMS.register("customer_collection_point", () -> new BlockItem(CUSTOMER_COLLECTION_POINT.get(), new Item.Properties()));

    private ModBlocks() { }
}
