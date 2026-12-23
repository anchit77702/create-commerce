package com.noddy.createcommerce.registry;

import com.noddy.createcommerce.CreateCommerce;
import com.noddy.createcommerce.item.CiviumSurveyingRodItem;
import com.noddy.createcommerce.item.ShopManagementToolItem;
import com.noddy.createcommerce.item.ShoppingClipboardItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredItem;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateCommerce.MOD_ID);

    public static final DeferredItem<Item> CIVIUM_ALLOY = ITEMS.register("civium_alloy", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> CIVIUM_NUGGET = ITEMS.register("civium_nugget", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> COMMERCE_COIN = ITEMS.register("commerce_coin", () -> new Item(new Item.Properties().stacksTo(64)));
    public static final DeferredItem<Item> SURVEYING_ROD = ITEMS.register("surveying_rod", () -> new CiviumSurveyingRodItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> SHOP_MANAGEMENT_TOOL = ITEMS.register("shop_management_tool", () -> new ShopManagementToolItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> SHOPPING_CLIPBOARD = ITEMS.register("shopping_clipboard", () -> new ShoppingClipboardItem(new Item.Properties().stacksTo(1)));

    private ModItems() { }
}
