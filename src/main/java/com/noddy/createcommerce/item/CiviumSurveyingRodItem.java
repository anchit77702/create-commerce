package com.noddy.createcommerce.item;

import com.noddy.createcommerce.land.LandPlot;
import com.noddy.createcommerce.land.LandSavedData;
import com.noddy.createcommerce.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

import java.util.Optional;

public final class CiviumSurveyingRodItem extends Item {
    public CiviumSurveyingRodItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(context.getLevel() instanceof ServerLevel level)
                || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.PASS;
        }

        LandSavedData landData = LandSavedData.get(level);
        BlockPos clicked = context.getClickedPos().immutable();
        Optional<LandSavedData.PendingSelection> pending = landData.getPendingSelection(player.getUUID());

        if (pending.isEmpty()) {
            landData.setPendingSelection(player.getUUID(), level.dimension().location(), clicked);
            player.sendSystemMessage(Component.literal(
                    "First corner set at X=" + clicked.getX() + ", Z=" + clicked.getZ()
                            + ". Right-click the opposite corner to preview and register your plot."
            ));
            return InteractionResult.CONSUME;
        }

        LandSavedData.PendingSelection selection = pending.get();
        if (!selection.dimension().equals(level.dimension().location())) {
            landData.clearPendingSelection(player.getUUID());
            player.sendSystemMessage(Component.literal("Your first corner was in another dimension. Start the selection again."));
            return InteractionResult.FAIL;
        }

        BlockPos first = selection.firstCorner();
        String error = landData.validatePrivateClaim(level.dimension().location(), player.getUUID(), first, clicked);
        if (!error.isEmpty()) {
            landData.clearPendingSelection(player.getUUID());
            player.sendSystemMessage(Component.literal("Land claim rejected: " + error));
            return InteractionResult.FAIL;
        }

        int minX = Math.min(first.getX(), clicked.getX());
        int maxX = Math.max(first.getX(), clicked.getX());
        int minZ = Math.min(first.getZ(), clicked.getZ());
        int maxZ = Math.max(first.getZ(), clicked.getZ());
        int requiredNuggets = (maxX - minX + 1) * (maxZ - minZ + 1);

        long availableValue = CiviumNuggetInventory.count(player);
        if (!CiviumNuggetInventory.consume(player, requiredNuggets)) {
            player.sendSystemMessage(Component.literal(
                    "Claim needs " + requiredNuggets + " Nugget-equivalent units; you have " + availableValue
                            + ". One Civium Alloy counts as 9 Nuggets. Your first corner is still selected."
            ));
            return InteractionResult.FAIL;
        }

        LandPlot plot = landData.createPrivateClaim(level, player.getUUID(), first, clicked);
        landData.clearPendingSelection(player.getUUID());
        long width = (long) plot.maxX() - plot.minX() + 1L;
        long depth = (long) plot.maxZ() - plot.minZ() + 1L;
        player.sendSystemMessage(Component.literal(
                "Private Shop Land registered: " + width + " x " + depth + " blocks ("
                        + plot.area() + " actual blocks). Civium cost: " + plot.originalCiviumCost()
                        + " Nugget-equivalent units. Plot ID: " + plot.id().toString().substring(0, 8)
        ));
        return InteractionResult.CONSUME;
    }

}
