package com.noddy.createcommerce.blockentity;

import com.noddy.createcommerce.land.LandPlot;
import com.noddy.createcommerce.land.LandSavedData;
import com.noddy.createcommerce.land.ShopRecord;
import com.noddy.createcommerce.land.ShopSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/** Persistent representative product, asking price, stock-chest link and temporary link request. */
public final class DisplayTableBlockEntity extends BlockEntity {
    private ItemStack displayedItem = ItemStack.EMPTY;
    private long priceUnits = 0L;
    private BlockPos linkedChest;
    private UUID linkOwner;
    private long linkExpiresAt;

    public DisplayTableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DISPLAY_TABLE.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!(level instanceof ServerLevel serverLevel)) return;
        var dimension = serverLevel.dimension().location();
        LandPlot plot = LandSavedData.get(serverLevel)
                .getPlotAt(dimension, worldPosition.getX(), worldPosition.getZ()).orElse(null);
        if (plot == null) return;
        ShopSavedData shopData = ShopSavedData.get(serverLevel);
        ShopRecord shop = shopData.getShops().stream()
                .filter(candidate -> candidate.plotId().equals(plot.id()) && candidate.dimension().equals(dimension))
                .findFirst().orElse(null);
        if (shop != null) shopData.registerInfrastructure(shop, worldPosition, "display_table");
        else shopData.registerLegacyInfrastructure(plot, dimension, worldPosition, "display_table");
    }

    public ItemStack getDisplayedItem() { return displayedItem.copy(); }
    public long getPriceUnits() { return priceUnits; }
    public BlockPos getLinkedChest() { return linkedChest == null ? null : linkedChest.immutable(); }
    public boolean isLinked() { return linkedChest != null; }

    public void setDisplayedItem(ItemStack stack) {
        displayedItem = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        changedAndSync();
    }

    public void setPriceUnits(long price) {
        priceUnits = Math.max(0L, price);
        changedAndSync();
    }

    public void startLink(UUID owner, long expiry) {
        linkOwner = owner;
        linkExpiresAt = expiry;
        changedAndSync();
    }

    public boolean isAwaitingLink(UUID owner, long now) {
        if (linkOwner == null) return false;
        if (now > linkExpiresAt) {
            linkOwner = null;
            linkExpiresAt = 0L;
            setChanged();
            return false;
        }
        return linkOwner.equals(owner);
    }

    public boolean completeLink(UUID owner, BlockPos chestPos, long now) {
        if (!isAwaitingLink(owner, now)) return false;
        linkedChest = chestPos.immutable();
        linkOwner = null;
        linkExpiresAt = 0L;
        changedAndSync();
        return true;
    }

    public void clearLink() {
        linkedChest = null;
        linkOwner = null;
        linkExpiresAt = 0L;
        changedAndSync();
    }

    public void cancelPendingLink() {
        linkOwner = null;
        linkExpiresAt = 0L;
        changedAndSync();
    }

    public long countMatchingStock(ServerLevel level) {
        return countMatchingStock(level, displayedItem);
    }

    /** Counts exact item+component matches for a cart snapshot. */
    public long countMatchingStock(ServerLevel level, ItemStack product) {
        if (product == null || product.isEmpty() || linkedChest == null || !level.hasChunkAt(linkedChest)) return 0L;
        if (!(level.getBlockEntity(linkedChest) instanceof CiviumChestBlockEntity chest)) return 0L;
        long count = 0L;
        for (int i = 0; i < chest.getContainerSize(); i++) {
            ItemStack stored = chest.getItem(i);
            if (!stored.isEmpty() && ItemStack.isSameItemSameComponents(product, stored)) {
                count += stored.getCount();
            }
        }
        return count;
    }

    public boolean hasValidChest(ServerLevel level) {
        return linkedChest != null && level.hasChunkAt(linkedChest)
                && level.getBlockEntity(linkedChest) instanceof CiviumChestBlockEntity;
    }

    private void changedAndSync() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!displayedItem.isEmpty()) tag.put("DisplayedItem", displayedItem.save(registries));
        tag.putLong("PriceUnits", priceUnits);
        if (linkedChest != null) tag.putLong("LinkedChest", linkedChest.asLong());
        if (linkOwner != null) tag.putUUID("LinkOwner", linkOwner);
        tag.putLong("LinkExpiresAt", linkExpiresAt);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        displayedItem = tag.contains("DisplayedItem")
                ? ItemStack.parseOptional(registries, tag.getCompound("DisplayedItem")) : ItemStack.EMPTY;
        priceUnits = Math.max(0L, tag.getLong("PriceUnits"));
        linkedChest = tag.contains("LinkedChest") ? BlockPos.of(tag.getLong("LinkedChest")) : null;
        linkOwner = tag.hasUUID("LinkOwner") ? tag.getUUID("LinkOwner") : null;
        linkExpiresAt = tag.getLong("LinkExpiresAt");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet,
                              HolderLookup.Provider registries) {
        super.onDataPacket(connection, packet, registries);
    }
}
