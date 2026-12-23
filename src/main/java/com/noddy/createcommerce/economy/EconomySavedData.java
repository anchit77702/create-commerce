package com.noddy.createcommerce.economy;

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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** World-wide currency policy, member registry, exchange-station registry and issuance ledger. */
public final class EconomySavedData extends SavedData {
    private static final String DATA_NAME = "create_commerce_economy";
    public static final long DEFAULT_COINS_PER_ALLOY = 64L;
    public static final long MIN_RATE = 1L;
    public static final long MAX_RATE = 2_304L;
    public static final long DEFAULT_COINS_PER_MEMBER = 10_000L;
    public static final long MIN_COINS_PER_MEMBER = 1L;
    public static final long MAX_COINS_PER_MEMBER = 1_000_000_000L;
    /** Exchange ATMs follow the same dimension-local 1,000 x 1,000 grid used by land quota regions. */
    public static final int EXCHANGE_REGION_SIZE = 1_000;
    private static final int MAX_RECORDS = 2_000;

    public record ExchangeRecord(UUID transactionId, UUID playerId, int alloyCount, long coinsIssued,
                                 long gameTime, ResourceLocation dimension, BlockPos displayPos) {
        public ExchangeRecord { displayPos = displayPos.immutable(); }
    }

    public record ExchangeStation(ResourceLocation dimension, BlockPos pos, boolean legacy) {
        public ExchangeStation { pos = pos.immutable(); }
    }

    private long coinsPerAlloy = DEFAULT_COINS_PER_ALLOY;
    private long coinsPerMember = DEFAULT_COINS_PER_MEMBER;
    /** Cumulative coins ever issued by the exchange system; lost coins do not restore minting capacity. */
    private long totalCoinsMinted;
    private final Set<UUID> members = new HashSet<>();
    private final List<ExchangeRecord> records = new ArrayList<>();
    private final List<ExchangeStation> exchangeStations = new ArrayList<>();
    private boolean playerDataScanned;
    private boolean legacyStationsMigrated;

    public static EconomySavedData get(ServerLevel level) { return get(level.getServer()); }

    public static EconomySavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(EconomySavedData::new, EconomySavedData::load, DataFixTypes.LEVEL), DATA_NAME);
    }

    public static EconomySavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        EconomySavedData data = new EconomySavedData();
        long rate = tag.getLong("CoinsPerAlloy");
        if (rate >= MIN_RATE && rate <= MAX_RATE) data.coinsPerAlloy = rate;
        long perMember = tag.contains("CoinsPerMember") ? tag.getLong("CoinsPerMember") : DEFAULT_COINS_PER_MEMBER;
        if (perMember >= MIN_COINS_PER_MEMBER && perMember <= MAX_COINS_PER_MEMBER) data.coinsPerMember = perMember;

        ListTag savedRecords = tag.getList("ExchangeRecords", Tag.TAG_COMPOUND);
        long legacyIssued = 0L;
        int start = Math.max(0, savedRecords.size() - MAX_RECORDS);
        for (int i = start; i < savedRecords.size(); i++) {
            CompoundTag entry = savedRecords.getCompound(i);
            try {
                long issued = Math.max(0L, entry.getLong("CoinsIssued"));
                legacyIssued = saturatingAdd(legacyIssued, issued);
                data.records.add(new ExchangeRecord(
                        entry.getUUID("TransactionId"), entry.getUUID("PlayerId"),
                        entry.getInt("AlloyCount"), issued,
                        entry.getLong("GameTime"), ResourceLocation.parse(entry.getString("Dimension")),
                        BlockPos.of(entry.getLong("DisplayPos"))));
            } catch (RuntimeException ignored) {
                // Ignore malformed audit entries rather than preventing an existing world from loading.
            }
        }
        // v0.1.8 had no cumulative mint counter. Seed from the retained audit history as a conservative migration floor.
        data.totalCoinsMinted = tag.contains("TotalCoinsMinted")
                ? Math.max(0L, tag.getLong("TotalCoinsMinted")) : legacyIssued;

        ListTag savedMembers = tag.getList("KnownMembers", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedMembers.size(); i++) {
            try { data.members.add(savedMembers.getCompound(i).getUUID("Player")); }
            catch (RuntimeException ignored) { }
        }
        data.playerDataScanned = tag.getBoolean("PlayerDataScanned");

        ListTag savedStations = tag.getList("ExchangeStations", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedStations.size(); i++) {
            CompoundTag entry = savedStations.getCompound(i);
            try {
                data.exchangeStations.add(new ExchangeStation(
                        ResourceLocation.parse(entry.getString("Dimension")),
                        BlockPos.of(entry.getLong("Pos")), entry.getBoolean("Legacy")));
            } catch (RuntimeException ignored) { }
        }
        data.legacyStationsMigrated = tag.getBoolean("LegacyStationsMigrated");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("DataVersion", 2);
        tag.putLong("CoinsPerAlloy", coinsPerAlloy);
        tag.putLong("CoinsPerMember", coinsPerMember);
        tag.putLong("TotalCoinsMinted", totalCoinsMinted);
        tag.putBoolean("PlayerDataScanned", playerDataScanned);
        tag.putBoolean("LegacyStationsMigrated", legacyStationsMigrated);

        ListTag savedRecords = new ListTag();
        for (ExchangeRecord record : records) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("TransactionId", record.transactionId());
            entry.putUUID("PlayerId", record.playerId());
            entry.putInt("AlloyCount", record.alloyCount());
            entry.putLong("CoinsIssued", record.coinsIssued());
            entry.putLong("GameTime", record.gameTime());
            entry.putString("Dimension", record.dimension().toString());
            entry.putLong("DisplayPos", record.displayPos().asLong());
            savedRecords.add(entry);
        }
        tag.put("ExchangeRecords", savedRecords);

        ListTag savedMembers = new ListTag();
        for (UUID member : members) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Player", member);
            savedMembers.add(entry);
        }
        tag.put("KnownMembers", savedMembers);

        ListTag savedStations = new ListTag();
        for (ExchangeStation station : exchangeStations) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Dimension", station.dimension().toString());
            entry.putLong("Pos", station.pos().asLong());
            entry.putBoolean("Legacy", station.legacy());
            savedStations.add(entry);
        }
        tag.put("ExchangeStations", savedStations);
        return tag;
    }

    private static long saturatingAdd(long a, long b) {
        if (b > 0L && a > Long.MAX_VALUE - b) return Long.MAX_VALUE;
        return a + b;
    }

    private static long saturatingMultiply(long a, long b) {
        if (a == 0L || b == 0L) return 0L;
        if (a > Long.MAX_VALUE / b) return Long.MAX_VALUE;
        return a * b;
    }

    public long getCoinsPerAlloy() { return coinsPerAlloy; }
    public boolean setCoinsPerAlloy(long value) {
        if (value < MIN_RATE || value > MAX_RATE) return false;
        coinsPerAlloy = value; setDirty(); return true;
    }

    public long getCoinsPerMember() { return coinsPerMember; }
    public boolean setCoinsPerMember(long value) {
        if (value < MIN_COINS_PER_MEMBER || value > MAX_COINS_PER_MEMBER) return false;
        coinsPerMember = value; setDirty(); return true;
    }

    public boolean registerMember(UUID player) {
        boolean added = members.add(player);
        if (added) setDirty();
        return added;
    }

    public int getMemberCount() { return members.size(); }
    public boolean hasMember(UUID player) { return members.contains(player); }
    public long getWorldCoinCap() { return saturatingMultiply((long) members.size(), coinsPerMember); }
    public long getTotalCoinsMinted() { return totalCoinsMinted; }
    public long getRemainingCoinSupply() { return Math.max(0L, getWorldCoinCap() - Math.min(getWorldCoinCap(), totalCoinsMinted)); }

    /** Administrative reconciliation hook for worlds upgraded from releases without a cumulative mint counter. */
    public boolean setTotalCoinsMinted(long value) {
        if (value < 0L) return false;
        totalCoinsMinted = value; setDirty(); return true;
    }

    public boolean recordExchange(UUID player, int alloyCount, long coinsIssued,
                                   long gameTime, ResourceLocation dimension, BlockPos displayPos) {
        if (alloyCount <= 0 || coinsIssued <= 0L || coinsIssued > getRemainingCoinSupply()) return false;
        totalCoinsMinted = saturatingAdd(totalCoinsMinted, coinsIssued);
        records.add(new ExchangeRecord(UUID.randomUUID(), player, alloyCount, coinsIssued,
                gameTime, dimension, displayPos));
        while (records.size() > MAX_RECORDS) records.remove(0);
        setDirty();
        return true;
    }

    public List<ExchangeRecord> getRecentRecords(int limit) {
        int from = Math.max(0, records.size() - Math.max(0, limit));
        return List.copyOf(records.subList(from, records.size()));
    }

    public boolean isPlayerDataScanned() { return playerDataScanned; }
    public void markPlayerDataScanned() { if (!playerDataScanned) { playerDataScanned = true; setDirty(); } }
    public boolean areLegacyStationsMigrated() { return legacyStationsMigrated; }
    public void markLegacyStationsMigrated() { if (!legacyStationsMigrated) { legacyStationsMigrated = true; setDirty(); } }

    public boolean isExchangeStationAt(ResourceLocation dimension, BlockPos pos) {
        return exchangeStations.stream().anyMatch(station -> station.dimension().equals(dimension) && station.pos().equals(pos));
    }

    public ExchangeStation findExchangeStationInRegion(ResourceLocation dimension, BlockPos pos) {
        int regionX = Math.floorDiv(pos.getX(), EXCHANGE_REGION_SIZE);
        int regionZ = Math.floorDiv(pos.getZ(), EXCHANGE_REGION_SIZE);
        return exchangeStations.stream().filter(station -> station.dimension().equals(dimension)
                && Math.floorDiv(station.pos().getX(), EXCHANGE_REGION_SIZE) == regionX
                && Math.floorDiv(station.pos().getZ(), EXCHANGE_REGION_SIZE) == regionZ).findFirst().orElse(null);
    }

    public boolean hasExchangeStationInRegion(ResourceLocation dimension, BlockPos pos) {
        return findExchangeStationInRegion(dimension, pos) != null;
    }

    /** Registers a newly placed exchange ATM only if its dimension-local 1,000 x 1,000 region is vacant. */
    public boolean registerExchangeStation(ResourceLocation dimension, BlockPos pos) {
        if (isExchangeStationAt(dimension, pos)) return true;
        if (hasExchangeStationInRegion(dimension, pos)) return false;
        exchangeStations.add(new ExchangeStation(dimension, pos, false));
        setDirty();
        return true;
    }

    /** Existing v0.1.8 shop displays are grandfathered during migration; new placements still obey the regional limit. */
    public boolean registerLegacyExchangeStation(ResourceLocation dimension, BlockPos pos) {
        if (isExchangeStationAt(dimension, pos)) return true;
        if (hasExchangeStationInRegion(dimension, pos)) return false;
        exchangeStations.add(new ExchangeStation(dimension, pos, true));
        setDirty();
        return true;
    }

    public void removeExchangeStation(ResourceLocation dimension, BlockPos pos) {
        if (exchangeStations.removeIf(station -> station.dimension().equals(dimension) && station.pos().equals(pos))) {
            setDirty();
        }
    }

    public List<ExchangeStation> getExchangeStations() { return List.copyOf(exchangeStations); }
}
