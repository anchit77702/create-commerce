package com.noddy.createcommerce.registry;

import com.noddy.createcommerce.blockentity.DisplayTableBlockEntity;
import com.mojang.serialization.MapCodec;
import com.noddy.createcommerce.land.ShopRecord;
import com.noddy.createcommerce.land.ShopSavedData;
import com.noddy.createcommerce.retail.ShoppingCartService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.Containers;

public final class DisplayTableBlock extends BaseEntityBlock {
    private static final MapCodec<DisplayTableBlock> CODEC = simpleCodec(DisplayTableBlock::new);

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    public DisplayTableBlock(BlockBehaviour.Properties properties) { super(properties); }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new DisplayTableBlockEntity(pos, state); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (stack.is(ModItems.SHOPPING_CLIPBOARD.get())) {
            if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
            if (level instanceof ServerLevel && player instanceof ServerPlayer serverPlayer
                    && level.getBlockEntity(pos) instanceof DisplayTableBlockEntity display) {
                ItemStack product = display.getDisplayedItem();
                int amount = 1;
                ShoppingCartService.addCurrentDisplay(serverPlayer, display, pos, amount);
                return ItemInteractionResult.CONSUME;
            }
            return ItemInteractionResult.FAIL;
        }
        if (stack.is(ModItems.SHOP_MANAGEMENT_TOOL.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (stack.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)
                || !(serverLevel.getBlockEntity(pos) instanceof DisplayTableBlockEntity display)) return ItemInteractionResult.FAIL;

        ShopRecord shop = ShopSavedData.get(serverLevel)
                .getShopContainingXZ(serverLevel.dimension().location(), pos.getX(), pos.getZ()).orElse(null);
        if (shop == null || !shop.owner().equals(serverPlayer.getUUID())) {
            ItemStack product = display.getDisplayedItem();
            int amount = serverPlayer.isShiftKeyDown() && !product.isEmpty() ? product.getMaxStackSize() : 1;
            ShoppingCartService.addCurrentDisplay(serverPlayer, display, pos, amount);
            return ItemInteractionResult.CONSUME;
        }

        ItemStack oldSample = display.getDisplayedItem();
        display.setDisplayedItem(stack.copyWithCount(1));
        if (!serverPlayer.getAbilities().instabuild) stack.shrink(1);
        if (!oldSample.isEmpty()) {
            if (!serverPlayer.getInventory().add(oldSample)) serverPlayer.drop(oldSample, false);
        }
        serverPlayer.sendSystemMessage(Component.literal("Display product set to " + display.getDisplayedItem().getHoverName().getString()
                + ". One sample item is stored by the table. Set its price with /commerce price <amount> while looking at it."));
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)
                || !(serverLevel.getBlockEntity(pos) instanceof DisplayTableBlockEntity display)) return InteractionResult.PASS;
        ShopRecord shop = ShopSavedData.get(serverLevel)
                .getShopContainingXZ(serverLevel.dimension().location(), pos.getX(), pos.getZ()).orElse(null);
        if (shop == null || !shop.owner().equals(serverPlayer.getUUID())) {
            int amount = serverPlayer.isSecondaryUseActive() ? Math.max(1, display.getDisplayedItem().getMaxStackSize()) : 1;
            ShoppingCartService.addCurrentDisplay(serverPlayer, display, pos, amount);
            return InteractionResult.CONSUME;
        }

        if (serverPlayer.isShiftKeyDown()) {
            if (display.isLinked()) {
                display.clearLink();
                serverPlayer.sendSystemMessage(Component.literal("Stock link removed. Shift-right-click again to start a new link."));
            } else {
                display.startLink(serverPlayer.getUUID(), serverLevel.getGameTime() + 20L * 30L);
                serverPlayer.sendSystemMessage(Component.literal("Stock-link mode started. Right-click a Civium Chest in the same shop within 10 blocks (straight-line distance). Expires in 30 seconds."));
            }
            return InteractionResult.CONSUME;
        }
        sendDisplayStatus(serverLevel, serverPlayer, display);
        return InteractionResult.CONSUME;
    }

    private static void sendDisplayStatus(ServerLevel level, ServerPlayer player, DisplayTableBlockEntity display) {
        ItemStack product = display.getDisplayedItem();
        String productName = product.isEmpty() ? "Not configured" : product.getHoverName().getString();
        String price = display.getPriceUnits() > 0 ? display.getPriceUnits() + " Commerce Coins per item" : "Not set";
        String stock;
        if (!display.isLinked()) stock = "No stock chest linked";
        else if (!display.hasValidChest(level)) stock = "Linked chest missing/unloaded";
        else stock = display.countMatchingStock(level) + " matching items";
        player.sendSystemMessage(Component.literal("Display Table — Product: " + productName
                + " | Price: " + price + " | Stock: " + stock));
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()
                && level.getBlockEntity(pos) instanceof DisplayTableBlockEntity display) {
            ItemStack sample = display.getDisplayedItem();
            if (!sample.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), sample);
            if (level instanceof ServerLevel serverLevel) {
                ShopSavedData.get(serverLevel).removeInfrastructure(serverLevel, serverLevel.dimension().location(), pos);
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
