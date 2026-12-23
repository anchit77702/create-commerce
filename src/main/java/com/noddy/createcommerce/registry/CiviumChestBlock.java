package com.noddy.createcommerce.registry;

import com.noddy.createcommerce.blockentity.CiviumChestBlockEntity;
import com.noddy.createcommerce.blockentity.DisplayTableBlockEntity;
import com.noddy.createcommerce.land.ShopRecord;
import com.noddy.createcommerce.land.ShopSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.Containers;

public final class CiviumChestBlock extends BaseEntityBlock {
    private static final MapCodec<CiviumChestBlock> CODEC = simpleCodec(CiviumChestBlock::new);

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    public CiviumChestBlock(BlockBehaviour.Properties properties) { super(properties); }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CiviumChestBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;

        DisplayTableBlockEntity pending = findPendingDisplay(serverLevel, pos, serverPlayer);
        if (pending != null) {
            ShopRecord displayShop = ShopSavedData.get(serverLevel)
                    .getShopContainingXZ(serverLevel.dimension().location(), pending.getBlockPos().getX(), pending.getBlockPos().getZ())
                    .orElse(null);
            ShopRecord chestShop = ShopSavedData.get(serverLevel)
                    .getShopContainingXZ(serverLevel.dimension().location(), pos.getX(), pos.getZ())
                    .orElse(null);
            if (displayShop == null || chestShop == null || !displayShop.id().equals(chestShop.id())
                    || !displayShop.owner().equals(serverPlayer.getUUID())) {
                pending.cancelPendingLink();
                serverPlayer.sendSystemMessage(Component.literal("The Display Table and Civium Chest must belong to the same shop you own."));
                return InteractionResult.CONSUME;
            }
            if (pending.getBlockPos().distSqr(pos) > 100.0D) {
                serverPlayer.sendSystemMessage(Component.literal("The Civium Chest must be within 10 blocks (straight-line distance) of the Display Table."));
                return InteractionResult.CONSUME;
            }
            pending.completeLink(serverPlayer.getUUID(), pos, serverLevel.getGameTime());
            serverPlayer.sendSystemMessage(Component.literal("Display Table linked to this Civium Chest. Stock counts will use exact item identity and components."));
            return InteractionResult.CONSUME;
        }

        ShopRecord shop = ShopSavedData.get(serverLevel)
                .getShopContainingXZ(serverLevel.dimension().location(), pos.getX(), pos.getZ()).orElse(null);
        if (shop == null || !shop.owner().equals(serverPlayer.getUUID())) {
            serverPlayer.sendSystemMessage(Component.literal("Only the owner of the registered shop can open its stock Civium Chest."));
            return InteractionResult.CONSUME;
        }
        BlockEntity blockEntity = serverLevel.getBlockEntity(pos);
        if (blockEntity instanceof CiviumChestBlockEntity chest) serverPlayer.openMenu(chest);
        return InteractionResult.CONSUME;
    }

    private static DisplayTableBlockEntity findPendingDisplay(ServerLevel level, BlockPos chestPos, ServerPlayer player) {
        int radius = 10;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = chestPos.getX() - radius; x <= chestPos.getX() + radius; x++) {
            for (int y = chestPos.getY() - radius; y <= chestPos.getY() + radius; y++) {
                for (int z = chestPos.getZ() - radius; z <= chestPos.getZ() + radius; z++) {
                    cursor.set(x, y, z);
                    if (!level.hasChunkAt(cursor) || cursor.distSqr(chestPos) > 100.0D) continue;
                    if (level.getBlockEntity(cursor) instanceof DisplayTableBlockEntity display
                            && display.isAwaitingLink(player.getUUID(), level.getGameTime())) return display;
                }
            }
        }
        return null;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof CiviumChestBlockEntity chest) Containers.dropContents(level, pos, chest);
            if (level instanceof ServerLevel serverLevel) {
                ShopSavedData.get(serverLevel).removeInfrastructure(serverLevel, serverLevel.dimension().location(), pos);
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
