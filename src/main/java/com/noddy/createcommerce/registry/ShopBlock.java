package com.noddy.createcommerce.registry;

import com.noddy.createcommerce.blockentity.ShopBlockEntity;
import com.noddy.createcommerce.land.LandPlot;
import com.noddy.createcommerce.land.LandSavedData;
import com.noddy.createcommerce.land.ShopRecord;
import com.noddy.createcommerce.land.ShopSavedData;
import com.noddy.createcommerce.retail.ShoppingCartService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class ShopBlock extends Block implements EntityBlock {
    public ShopBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ShopBlockEntity(pos, state);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            if (level.getBlockEntity(pos) instanceof ShopBlockEntity shopBlockEntity) {
                shopBlockEntity.dropAllContents();
            }
            ShopSavedData data = ShopSavedData.get(serverLevel);
            ShopRecord shop = data.getShopAtBlock(serverLevel.dimension().location(), pos).orElse(null);
            // A destroyed Shop Block can be replaced without losing its shop while fixtures still hold stock.
            if (shop != null && !data.hasInfrastructureForShop(shop.id())) {
                data.removeShopAtBlock(serverLevel.dimension().location(), pos);
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        // Held items are handled by useItemOn. Empty-hand interaction starts or
        // resumes a shopping session for every player, including the shop owner.
        // Sneak + empty-hand is reserved for recovering the owner's management tool.
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) return InteractionResult.sidedSuccess(true);
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }

        ShopSavedData shopData = ShopSavedData.get(serverLevel);
        ShopRecord shop = shopData.getShopAtBlock(serverLevel.dimension().location(), pos).orElse(null);
        if (shop == null) {
            LandPlot plot = LandSavedData.get(serverLevel)
                    .getPlotAt(serverLevel.dimension().location(), pos.getX(), pos.getZ()).orElse(null);
            if (plot == null || !plot.owner().equals(serverPlayer.getUUID())) {
                serverPlayer.sendSystemMessage(Component.literal("A Shop Block must be inside private Shop Land that you own."));
                return InteractionResult.CONSUME;
            }
            shop = shopData.registerShop(serverLevel, plot, pos);
        }
        // Owner and customers use the same normal interaction to enter the shop.
        // Sneaking at one's own Shop Block is reserved for the management/payment interface.
        if (shop.owner().equals(serverPlayer.getUUID()) && serverPlayer.isCrouching()) {
            boolean hasTool = serverPlayer.getInventory().items.stream()
                    .anyMatch(stack -> stack.is(ModItems.SHOP_MANAGEMENT_TOOL.get()))
                    || serverPlayer.getInventory().offhand.stream()
                    .anyMatch(stack -> stack.is(ModItems.SHOP_MANAGEMENT_TOOL.get()));
            if (!hasTool) {
                ItemStack tool = new ItemStack(ModItems.SHOP_MANAGEMENT_TOOL.get());
                if (!serverPlayer.getInventory().add(tool)) serverPlayer.drop(tool, false);
                serverPlayer.sendSystemMessage(Component.literal("Shop Management Tool reissued. Rename it in an anvil to set the shop name, then use it on this Shop Block to configure the operating boundary."));
            } else {
                if (serverLevel.getBlockEntity(pos) instanceof ShopBlockEntity shopBlockEntity) {
                    serverPlayer.openMenu(shopBlockEntity);
                } else {
                    serverPlayer.sendSystemMessage(Component.literal("The Shop payment output is unavailable. Try replacing the Shop Block."));
                }
            }
            return InteractionResult.CONSUME;
        }

        ShoppingCartService.enterShop(serverPlayer, shop);
        return InteractionResult.CONSUME;
    }
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(ModItems.SHOP_MANAGEMENT_TOOL.get())) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return ItemInteractionResult.FAIL;
        }
        ShopRecord shop = ShopSavedData.get(serverLevel)
                .getShopAtBlock(serverLevel.dimension().location(), pos).orElse(null);
        if (shop == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (stack.is(ModItems.SHOPPING_CLIPBOARD.get())) {
            ShoppingCartService.reviewAtShop(serverPlayer, shop);
            return ItemInteractionResult.CONSUME;
        }
        if (!shop.owner().equals(serverPlayer.getUUID())) {
            ShoppingCartService.enterShop(serverPlayer, shop);
            return ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

}
