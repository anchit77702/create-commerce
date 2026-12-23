package com.noddy.createcommerce.registry;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class LandSurveyorBlock extends Block {
    public LandSurveyorBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            boolean alreadyHasRod = serverPlayer.getInventory().items.stream()
                    .anyMatch(stack -> stack.is(ModItems.SURVEYING_ROD.get()))
                    || serverPlayer.getInventory().offhand.stream()
                    .anyMatch(stack -> stack.is(ModItems.SURVEYING_ROD.get()));

            if (!alreadyHasRod) {
                ItemStack rod = new ItemStack(ModItems.SURVEYING_ROD.get());
                if (!serverPlayer.getInventory().add(rod)) {
                    serverPlayer.drop(rod, false);
                }
                serverPlayer.sendSystemMessage(Component.literal("The Surveyor issues you a Civium Surveying Rod. Right-click two opposite corners to register private Shop Land."));
            } else {
                serverPlayer.sendSystemMessage(Component.literal("Use your Civium Surveying Rod to mark two opposite corners of a private plot."));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
