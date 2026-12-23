package com.noddy.createcommerce.retail;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** World-wide bounded sales ledger. A sale is recorded only after all checkout transfers succeed. */
public final class SalesSavedData extends SavedData {
    private static final String DATA_NAME = "create_commerce_sales";
    private static final int MAX_RECORDS = 2_000;

    public record SaleRecord(UUID transactionId, UUID shopId, UUID customerId, String shopName,
                             long totalCoins, long itemCount, int distinctLines, long gameTime,
                             ResourceLocation dimension, BlockPos shopBlockPos) {
        public SaleRecord {
            shopBlockPos = shopBlockPos.immutable();
            shopName = shopName == null ? "Shop" : shopName;
        }
    }

    private final List<SaleRecord> records = new ArrayList<>();

    public static SalesSavedData get(ServerLevel level) { return get(level.getServer()); }

    public static SalesSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(SalesSavedData::new, SalesSavedData::load, DataFixTypes.LEVEL), DATA_NAME);
    }

    public static SalesSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        SalesSavedData data = new SalesSavedData();
        ListTag saved = tag.getList("Sales", Tag.TAG_COMPOUND);
        int start = Math.max(0, saved.size() - MAX_RECORDS);
        for (int i = start; i < saved.size(); i++) {
            CompoundTag entry = saved.getCompound(i);
            try {
                data.records.add(new SaleRecord(entry.getUUID("TransactionId"), entry.getUUID("ShopId"),
                        entry.getUUID("CustomerId"), entry.getString("ShopName"),
                        Math.max(0L, entry.getLong("TotalCoins")), Math.max(0L, entry.getLong("ItemCount")),
                        Math.max(0, entry.getInt("DistinctLines")), entry.getLong("GameTime"),
                        ResourceLocation.parse(entry.getString("Dimension")), BlockPos.of(entry.getLong("ShopBlockPos"))));
            } catch (RuntimeException ignored) {
                // A malformed optional ledger row must not prevent the world from loading.
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("DataVersion", 1);
        ListTag saved = new ListTag();
        for (SaleRecord record : records) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("TransactionId", record.transactionId());
            entry.putUUID("ShopId", record.shopId());
            entry.putUUID("CustomerId", record.customerId());
            entry.putString("ShopName", record.shopName());
            entry.putLong("TotalCoins", record.totalCoins());
            entry.putLong("ItemCount", record.itemCount());
            entry.putInt("DistinctLines", record.distinctLines());
            entry.putLong("GameTime", record.gameTime());
            entry.putString("Dimension", record.dimension().toString());
            entry.putLong("ShopBlockPos", record.shopBlockPos().asLong());
            saved.add(entry);
        }
        tag.put("Sales", saved);
        return tag;
    }

    public SaleRecord recordSale(UUID shopId, UUID customerId, String shopName, long totalCoins,
                                 long itemCount, int distinctLines, long gameTime,
                                 ResourceLocation dimension, BlockPos shopBlockPos) {
        SaleRecord record = new SaleRecord(UUID.randomUUID(), shopId, customerId, shopName,
                totalCoins, itemCount, distinctLines, gameTime, dimension, shopBlockPos);
        records.add(record);
        while (records.size() > MAX_RECORDS) records.remove(0);
        setDirty();
        return record;
    }

    public List<SaleRecord> getRecentForShop(UUID shopId, int limit) {
        List<SaleRecord> result = new ArrayList<>();
        for (int i = records.size() - 1; i >= 0 && result.size() < Math.max(0, limit); i--) {
            SaleRecord record = records.get(i);
            if (record.shopId().equals(shopId)) result.add(record);
        }
        return List.copyOf(result);
    }
}
