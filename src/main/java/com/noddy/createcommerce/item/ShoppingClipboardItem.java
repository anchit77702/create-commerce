package com.noddy.createcommerce.item;

import com.noddy.createcommerce.retail.ShoppingCartService;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import com.noddy.createcommerce.blockentity.DisplayTableBlockEntity;
import net.minecraft.server.level.ServerPlayer;

/** Physical token for the customer's saved shopping session. */
public final class ShoppingClipboardItem extends Item {
    public ShoppingClipboardItem(Properties properties) { super(properties); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            ShoppingCartService.sendSummary(serverPlayer);
        }
        return InteractionResultHolder.sidedSuccess(held, level.isClientSide());
    }

    /** Sneaking skips Block#useItemOn, so the clipboard handles Shift-right-click here. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof DisplayTableBlockEntity display)) {
            return InteractionResult.PASS;
        }
        if (context.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        if (!(context.getPlayer() instanceof ServerPlayer serverPlayer)) return InteractionResult.FAIL;
        ItemStack product = display.getDisplayedItem();
        int amount = !product.isEmpty() && context.isSecondaryUseActive()
                ? Math.max(1, product.getMaxStackSize()) : 1;
        ShoppingCartService.addCurrentDisplay(serverPlayer, display, context.getClickedPos(), amount);
        return InteractionResult.CONSUME;
    }
}
