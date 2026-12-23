package com.noddy.createcommerce.registry;

import com.mojang.serialization.MapCodec;
import com.noddy.createcommerce.economy.EconomyService;
import com.noddy.createcommerce.economy.EconomySavedData;
import com.noddy.createcommerce.land.ShopSavedData;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.BlockHitResult;

/** Independent ATM-like station for the world-wide Civium Alloy to Commerce Coin exchange. */
public final class CurrencyExchangeDisplayBlock extends Block {
    private static final MapCodec<CurrencyExchangeDisplayBlock> CODEC = simpleCodec(CurrencyExchangeDisplayBlock::new);

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    public CurrencyExchangeDisplayBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        if (!ensureRegistered(serverLevel, serverPlayer, pos)) return InteractionResult.CONSUME;
        EconomyService.showRate(serverPlayer);
        return InteractionResult.CONSUME;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(ModItems.CIVIUM_ALLOY.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (hand != InteractionHand.MAIN_HAND) {
            if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
                serverPlayer.sendSystemMessage(Component.literal("Hold Civium Alloy in your main hand to exchange it."));
            }
            return ItemInteractionResult.CONSUME;
        }
        if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return ItemInteractionResult.FAIL;
        }
        if (!ensureRegistered(serverLevel, serverPlayer, pos)) return ItemInteractionResult.CONSUME;
        EconomyService.requestExchange(serverPlayer, stack, pos);
        return ItemInteractionResult.CONSUME;
    }

    private static boolean ensureRegistered(ServerLevel level, ServerPlayer player, BlockPos pos) {
        EconomySavedData economy = EconomySavedData.get(level);
        if (economy.isExchangeStationAt(level.dimension().location(), pos)) return true;

        // Lazy migration for older saves and command-placed blocks. A real block at this position
        // may claim a vacant region once; an occupied region cannot gain a second station.
        if (!level.getBlockState(pos).is(ModBlocks.CURRENCY_EXCHANGE_DISPLAY.get())) return false;
        if (economy.registerExchangeStation(level.dimension().location(), pos)) {
            player.sendSystemMessage(Component.literal("Currency Exchange ATM registered for this 1,000 x 1,000 area."));
            return true;
        }
        player.sendSystemMessage(Component.literal("Another Currency Exchange ATM is already registered in this 1,000 x 1,000 area. This duplicate station cannot be used."));
        return false;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            EconomySavedData.get(serverLevel).removeExchangeStation(serverLevel.dimension().location(), pos);
            // Remove v0.1.8 legacy shop-fixture metadata if this was an upgraded old station.
            ShopSavedData.get(serverLevel).removeInfrastructure(serverLevel, serverLevel.dimension().location(), pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
