package com.noddy.createcommerce.item;

import com.noddy.createcommerce.land.LandPlot;
import com.noddy.createcommerce.land.LandSavedData;
import com.noddy.createcommerce.land.ShopRecord;
import com.noddy.createcommerce.land.ShopSavedData;
import com.noddy.createcommerce.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

import java.util.Optional;

/** Selects and confirms the operating footprint for a registered Shop Block. */
public final class ShopManagementToolItem extends Item {
    private static final long SETUP_WINDOW_TICKS = 20L * 60L * 10L;
    private static final int MAX_BOUNDARY_SIDE = 128;
    private static final int MAX_NAME_LENGTH = 48;

    public ShopManagementToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        if (!(context.getLevel() instanceof ServerLevel level)
                || !(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.PASS;

        ShopSavedData shopData = ShopSavedData.get(level);
        LandSavedData landData = LandSavedData.get(level);
        BlockPos clicked = context.getClickedPos().immutable();

        if (level.getBlockState(clicked).is(ModBlocks.SHOP_BLOCK.get())) {
            return interactWithShopBlock(level, player, context, shopData, landData, clicked);
        }

        Optional<ShopSavedData.PendingShopSetup> pendingOptional = shopData.getPendingSetup(player.getUUID());
        if (pendingOptional.isEmpty()) {
            player.sendSystemMessage(Component.literal(
                    "First right-click the Shop Block you want to configure with the Shop Management Tool."));
            return InteractionResult.CONSUME;
        }

        ShopSavedData.PendingShopSetup pending = pendingOptional.get();
        if (!pending.dimension().equals(level.dimension().location())
                || level.getGameTime() > pending.expiresAtGameTime()) {
            shopData.clearPendingSetup(player.getUUID());
            player.sendSystemMessage(Component.literal("Shop setup expired or belongs to another dimension. Start again at the Shop Block."));
            return InteractionResult.CONSUME;
        }
        if (pending.boundaryReady()) {
            player.sendSystemMessage(Component.literal("Boundary preview is ready. Right-click the same Shop Block to confirm it."));
            return InteractionResult.CONSUME;
        }

        ShopRecord shop = shopData.getShopById(pending.shopId()).orElse(null);
        if (shop == null || !shop.owner().equals(player.getUUID())) {
            shopData.clearPendingSetup(player.getUUID());
            player.sendSystemMessage(Component.literal("This shop no longer exists or you do not own it."));
            return InteractionResult.CONSUME;
        }

        LandPlot plot = landData.getPlotAt(level.dimension().location(), clicked.getX(), clicked.getZ()).orElse(null);
        if (plot == null || !plot.id().equals(shop.plotId()) || !plot.owner().equals(player.getUUID())) {
            player.sendSystemMessage(Component.literal("Shop boundaries must be selected entirely inside the Shop Block's registered private land plot."));
            return InteractionResult.CONSUME;
        }

        if (!pending.hasFirstCorner()) {
            shopData.setFirstCorner(player.getUUID(), pending, clicked);
            player.sendSystemMessage(Component.literal("First shop-boundary corner set at X=" + clicked.getX()
                    + ", Z=" + clicked.getZ() + ". Right-click the opposite corner."));
            return InteractionResult.CONSUME;
        }

        BlockPos first = pending.firstCorner();
        int minX = Math.min(first.getX(), clicked.getX());
        int maxX = Math.max(first.getX(), clicked.getX());
        int minZ = Math.min(first.getZ(), clicked.getZ());
        int maxZ = Math.max(first.getZ(), clicked.getZ());
        int width = maxX - minX + 1;
        int depth = maxZ - minZ + 1;

        if (width > MAX_BOUNDARY_SIDE || depth > MAX_BOUNDARY_SIDE) {
            player.sendSystemMessage(Component.literal("A shop boundary cannot exceed 128 blocks on either side. Your first corner is still selected."));
            return InteractionResult.CONSUME;
        }
        if (!plot.containsXZ(minX, minZ) || !plot.containsXZ(maxX, maxZ)) {
            player.sendSystemMessage(Component.literal("The complete shop boundary must fit inside its registered private land plot. Your first corner is still selected."));
            return InteractionResult.CONSUME;
        }
        if (shop.shopBlockPos().getX() < minX || shop.shopBlockPos().getX() > maxX
                || shop.shopBlockPos().getZ() < minZ || shop.shopBlockPos().getZ() > maxZ) {
            player.sendSystemMessage(Component.literal("The Shop Block itself must be inside the shop boundary. Your first corner is still selected."));
            return InteractionResult.CONSUME;
        }
        if (shopData.hasConfiguredBoundaryOverlap(level.dimension().location(), shop.id(), minX, minZ, maxX, maxZ)) {
            player.sendSystemMessage(Component.literal("This shop boundary overlaps another registered shop. Choose a separate area."));
            return InteractionResult.CONSUME;
        }

        shopData.setProposedBoundary(player.getUUID(), pending, minX, minZ, maxX, maxZ);
        long area = (long) width * depth;
        player.sendSystemMessage(Component.literal("Shop boundary preview: " + width + " x " + depth
                + " blocks (" + area + " actual blocks). Right-click the same Shop Block to confirm."));
        return InteractionResult.CONSUME;
    }

    private InteractionResult interactWithShopBlock(ServerLevel level, ServerPlayer player, UseOnContext context,
                                                     ShopSavedData shopData, LandSavedData landData, BlockPos pos) {
        ShopRecord shop = shopData.getShopAtBlock(level.dimension().location(), pos).orElse(null);
        if (shop == null) {
            LandPlot plot = landData.getPlotAt(level.dimension().location(), pos.getX(), pos.getZ()).orElse(null);
            if (plot == null || !plot.owner().equals(player.getUUID())) {
                player.sendSystemMessage(Component.literal("A Shop Block must be registered inside private Shop Land that you own."));
                return InteractionResult.CONSUME;
            }
            shop = shopData.registerShop(level, plot, pos);
            player.sendSystemMessage(Component.literal("Legacy Shop Block registered to your private land."));
        }
        if (!shop.owner().equals(player.getUUID())) {
            player.sendSystemMessage(Component.literal("Only this shop's registered owner can configure it."));
            return InteractionResult.CONSUME;
        }

        Optional<ShopSavedData.PendingShopSetup> pendingOptional = shopData.getPendingSetup(player.getUUID());
        if (pendingOptional.isPresent() && player.isShiftKeyDown()) {
            shopData.clearPendingSetup(player.getUUID());
            shopData.startSetup(player.getUUID(), level.dimension().location(), shop.id(),
                    level.getGameTime() + SETUP_WINDOW_TICKS);
            player.sendSystemMessage(Component.literal("Previous setup cancelled. Select two opposite corners for "
                    + shop.name() + ", then return here to confirm."));
            return InteractionResult.CONSUME;
        }
        if (pendingOptional.isPresent()) {
            ShopSavedData.PendingShopSetup pending = pendingOptional.get();
            if (pending.shopId().equals(shop.id()) && pending.dimension().equals(level.dimension().location())
                    && pending.boundaryReady() && level.getGameTime() <= pending.expiresAtGameTime()) {
                int minX = pending.minX();
                int minZ = pending.minZ();
                int maxX = pending.maxX();
                int maxZ = pending.maxZ();
                LandPlot plot = landData.getPlotAt(level.dimension().location(), shop.shopBlockPos().getX(), shop.shopBlockPos().getZ()).orElse(null);
                int width = maxX - minX + 1;
                int depth = maxZ - minZ + 1;
                boolean shopBlockInsideBoundary = shop.shopBlockPos().getX() >= minX
                        && shop.shopBlockPos().getX() <= maxX
                        && shop.shopBlockPos().getZ() >= minZ
                        && shop.shopBlockPos().getZ() <= maxZ;
                if (plot == null || !plot.id().equals(shop.plotId()) || !plot.owner().equals(player.getUUID())
                        || width < 1 || depth < 1 || width > MAX_BOUNDARY_SIDE || depth > MAX_BOUNDARY_SIDE
                        || !plot.containsXZ(minX, minZ) || !plot.containsXZ(maxX, maxZ)
                        || !shopBlockInsideBoundary
                        || shopData.hasConfiguredBoundaryOverlap(level.dimension().location(), shop.id(), minX, minZ, maxX, maxZ)) {
                    shopData.clearPendingSetup(player.getUUID());
                    player.sendSystemMessage(Component.literal("Shop boundary validation failed. No changes were saved; start setup again."));
                    return InteractionResult.CONSUME;
                }

                String proposedName = context.getItemInHand().has(DataComponents.CUSTOM_NAME)
                        ? context.getItemInHand().get(DataComponents.CUSTOM_NAME).getString().trim() : "";
                if (proposedName.isBlank()) proposedName = shop.name();
                if (proposedName.length() > MAX_NAME_LENGTH) proposedName = proposedName.substring(0, MAX_NAME_LENGTH);
                ShopRecord configured = shopData.configureShop(shop.id(), proposedName, minX, minZ, maxX, maxZ).orElse(null);
                shopData.clearPendingSetup(player.getUUID());
                if (configured == null) {
                    player.sendSystemMessage(Component.literal("The shop record disappeared before setup could finish."));
                } else {
                    long area = (long) (maxX - minX + 1) * (maxZ - minZ + 1);
                    player.sendSystemMessage(Component.literal("Shop registered: " + configured.name() + " — "
                            + (maxX - minX + 1) + " x " + (maxZ - minZ + 1) + " blocks (" + area
                            + " actual blocks). The operating boundary is saved."));
                }
                return InteractionResult.CONSUME;
            }
            if (!pending.shopId().equals(shop.id())) {
                player.sendSystemMessage(Component.literal("You have another shop setup in progress. Finish or restart that setup first."));
                return InteractionResult.CONSUME;
            }
            if (level.getGameTime() > pending.expiresAtGameTime()) {
                shopData.clearPendingSetup(player.getUUID());
                player.sendSystemMessage(Component.literal("Shop setup expired. Right-click the Shop Block again to restart."));
                return InteractionResult.CONSUME;
            }
            player.sendSystemMessage(Component.literal("Select two opposite shop-boundary corners with the tool, then return here to confirm."));
            return InteractionResult.CONSUME;
        }

        shopData.startSetup(player.getUUID(), level.dimension().location(), shop.id(), level.getGameTime() + SETUP_WINDOW_TICKS);
        player.sendSystemMessage(Component.literal("Configuring " + shop.name()
                + ". Select two opposite corners inside this plot with the tool. Return to this Shop Block to confirm."));
        return InteractionResult.CONSUME;
    }
}
