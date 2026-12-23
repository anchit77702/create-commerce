package com.noddy.createcommerce.blockentity;

import com.noddy.createcommerce.CreateCommerce;
import com.noddy.createcommerce.registry.ModBlocks;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateCommerce.MOD_ID);

    public static final Supplier<BlockEntityType<CiviumChestBlockEntity>> CIVIUM_CHEST = BLOCK_ENTITY_TYPES.register(
            "civium_chest", () -> BlockEntityType.Builder.of(
                    CiviumChestBlockEntity::new, ModBlocks.CIVIUM_CHEST.get()).build(null));

    public static final Supplier<BlockEntityType<DisplayTableBlockEntity>> DISPLAY_TABLE = BLOCK_ENTITY_TYPES.register(
            "display_table", () -> BlockEntityType.Builder.of(
                    DisplayTableBlockEntity::new, ModBlocks.DISPLAY_TABLE.get()).build(null));

    public static final Supplier<BlockEntityType<ShopBlockEntity>> SHOP_BLOCK = BLOCK_ENTITY_TYPES.register(
            "shop_block", () -> BlockEntityType.Builder.of(
                    ShopBlockEntity::new, ModBlocks.SHOP_BLOCK.get()).build(null));

    private ModBlockEntities() { }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CIVIUM_CHEST.get(),
                (blockEntity, side) -> blockEntity.getItemHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SHOP_BLOCK.get(),
                (blockEntity, side) -> blockEntity.getPaymentHandler());
    }
}
