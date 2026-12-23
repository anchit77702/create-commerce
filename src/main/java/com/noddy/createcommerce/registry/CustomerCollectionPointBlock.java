package com.noddy.createcommerce.registry;

import com.mojang.serialization.MapCodec;
import com.noddy.createcommerce.blockentity.ShopBlockEntity;
import com.noddy.createcommerce.land.ShopRecord;
import com.noddy.createcommerce.land.ShopSavedData;
import com.noddy.createcommerce.retail.CheckoutService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Physical customer-facing pickup point for completed purchases at one shop. */
public final class CustomerCollectionPointBlock extends Block {
    private static final String INFRASTRUCTURE_KIND = "customer_collection_point";
    private static final MapCodec<CustomerCollectionPointBlock> CODEC = simpleCodec(CustomerCollectionPointBlock::new);

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    public CustomerCollectionPointBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }

        ShopSavedData shopData = ShopSavedData.get(serverLevel);
        ShopRecord shop = shopData.getShopContainingXZ(serverLevel.dimension().location(), pos.getX(), pos.getZ())
                .filter(ShopRecord::boundaryConfigured).orElse(null);
        if (shop == null || !shopData.hasInfrastructureAt(shop.id(), serverLevel.dimension().location(), pos, INFRASTRUCTURE_KIND)) {
            serverPlayer.sendSystemMessage(Component.literal("This Customer Collection Point is not registered to a configured shop."));
            return InteractionResult.CONSUME;
        }
        BlockPos shopBlockPos = shop.shopBlockPos();
        if (!serverLevel.hasChunkAt(shopBlockPos)
                || !(serverLevel.getBlockEntity(shopBlockPos) instanceof ShopBlockEntity shopBlockEntity)) {
            serverPlayer.sendSystemMessage(Component.literal("This shop's storage is unavailable. The Shop Block must be loaded."));
            return InteractionResult.CONSUME;
        }

        CheckoutService.collectFromCollectionPoint(serverPlayer, shopBlockEntity, pos);
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            ShopSavedData.get(serverLevel).removeInfrastructure(serverLevel, serverLevel.dimension().location(), pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
