package com.noddy.createcommerce.registry;

import com.noddy.createcommerce.item.CiviumNuggetInventory;
import com.noddy.createcommerce.land.LandPlot;
import com.noddy.createcommerce.land.LandSavedData;
import com.noddy.createcommerce.land.ShopSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.Optional;

/**
 * Reclaims one private Shop Land plot. The first interaction previews the cost;
 * the second interaction at the same block confirms the operation.
 */
public final class LandNormaliserBlock extends Block {
    private static final long CONFIRMATION_WINDOW_TICKS = 20L * 30L;

    public LandNormaliserBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }

        LandSavedData landData = LandSavedData.get(serverLevel);
        BlockPos normaliserPos = pos.immutable();
        Optional<LandPlot> plotAtBlock = landData.getPlotAt(
                serverLevel.dimension().location(), normaliserPos.getX(), normaliserPos.getZ());

        if (plotAtBlock.isEmpty()) {
            landData.clearPendingNormalisation(serverPlayer.getUUID());
            serverPlayer.sendSystemMessage(Component.literal(
                    "Place the Land Normaliser inside a private Shop Land plot you own."));
            return InteractionResult.CONSUME;
        }

        LandPlot plot = plotAtBlock.get();
        if (!plot.owner().equals(serverPlayer.getUUID())) {
            landData.clearPendingNormalisation(serverPlayer.getUUID());
            serverPlayer.sendSystemMessage(Component.literal(
                    "You can only normalise private Shop Land plots that you own."));
            return InteractionResult.CONSUME;
        }

        ShopSavedData shopData = ShopSavedData.get(serverLevel);
        if (shopData.hasInfrastructureForPlot(plot.id())) {
            landData.clearPendingNormalisation(serverPlayer.getUUID());
            serverPlayer.sendSystemMessage(Component.literal(
                    "This plot still contains shop infrastructure (Display Tables, Civium Chests or a Customer Collection Point). Remove all shop fixtures before normalising the land. Exchange ATMs are independent and do not block land reclamation."));
            return InteractionResult.CONSUME;
        }
        if (shopData.hasShopForPlot(plot.id())) {
            landData.clearPendingNormalisation(serverPlayer.getUUID());
            serverPlayer.sendSystemMessage(Component.literal(
                    "This plot still contains a registered shop. Break its Shop Block after removing all shop infrastructure before normalising the land."));
            return InteractionResult.CONSUME;
        }

        long requiredNuggets = plot.originalCiviumCost();
        if (requiredNuggets <= 0L) {
            landData.clearPendingNormalisation(serverPlayer.getUUID());
            serverPlayer.sendSystemMessage(Component.literal(
                    "This plot has no valid recorded Civium conversion cost and cannot be normalised."));
            return InteractionResult.CONSUME;
        }

        long now = serverLevel.getGameTime();
        Optional<LandSavedData.PendingNormalisation> pending =
                landData.getPendingNormalisation(serverPlayer.getUUID());
        boolean confirming = pending.filter(selection ->
                selection.dimension().equals(serverLevel.dimension().location())
                        && selection.normaliserPos().equals(normaliserPos)
                        && selection.plotId().equals(plot.id())
                        && now <= selection.expiresAtGameTime()).isPresent();

        if (!confirming) {
            landData.setPendingNormalisation(
                    serverPlayer.getUUID(),
                    serverLevel.dimension().location(),
                    normaliserPos,
                    plot.id(),
                    now + CONFIRMATION_WINDOW_TICKS
            );
            long width = (long) plot.maxX() - plot.minX() + 1L;
            long depth = (long) plot.maxZ() - plot.minZ() + 1L;
            long available = CiviumNuggetInventory.count(serverPlayer);
            serverPlayer.sendSystemMessage(Component.literal(
                    "Land Normaliser preview: " + width + " x " + depth + " blocks ("
                            + plot.area() + " actual blocks). Reclaim cost: " + requiredNuggets
                            + " Nugget-equivalent value. You have " + available
                            + " equivalent units (1 Civium Alloy = 9 Nuggets). Right-click this block again within 30 seconds to confirm."
            ));
            return InteractionResult.CONSUME;
        }

        long available = CiviumNuggetInventory.count(serverPlayer);
        if (available < requiredNuggets) {
            serverPlayer.sendSystemMessage(Component.literal(
                    "Not enough Civium value to normalise this plot. Required: "
                            + requiredNuggets + " Nugget-equivalent units; available: " + available
                            + ". One Civium Alloy counts as 9 Nuggets. No land or items were changed. Add more value and confirm again within 30 seconds."
            ));
            return InteractionResult.CONSUME;
        }

        // All checks are performed before charging. The operation runs on the
        // server thread, so the checked inventory cannot be changed by another
        // game interaction between this check and the following removal.
        Optional<LandPlot> removed = landData.removePrivateClaim(plot.id(), serverPlayer.getUUID());
        if (removed.isEmpty()) {
            landData.clearPendingNormalisation(serverPlayer.getUUID());
            serverPlayer.sendSystemMessage(Component.literal(
                    "The plot changed before it could be normalised. Nothing was charged; inspect it and try again."));
            return InteractionResult.CONSUME;
        }

        if (!CiviumNuggetInventory.consume(serverPlayer, requiredNuggets)) {
            // Defensive rollback. This should not occur on the single server
            // thread after the preceding count check, but prevents free removal
            // if a future inventory hook changes that assumption.
            landData.restorePrivateClaim(removed.get());
            serverPlayer.sendSystemMessage(Component.literal(
                    "The Civium payment could not be completed. The land claim has been restored."));
            return InteractionResult.CONSUME;
        }

        landData.clearPendingNormalisation(serverPlayer.getUUID());
        serverPlayer.sendSystemMessage(Component.literal(
                "Shop Land normalised. " + requiredNuggets
                        + " Nugget-equivalent units consumed. The terrain is unchanged, and the land is now Living Land."));
        return InteractionResult.CONSUME;
    }
}
