package com.noddy.createcommerce.land;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import com.noddy.createcommerce.registry.ModBlocks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Dimension-scoped persistence for physical shops and in-progress setup selections. */
public final class ShopSavedData extends SavedData {
    private static final String DATA_NAME = "create_commerce_shops";
    private static final int DATA_VERSION = 2;
    private static final UUID LEGACY_FIXTURE_SHOP_ID = new UUID(0L, 0L);

    private final List<ShopRecord> shops = new ArrayList<>();
    private final Map<UUID, PendingShopSetup> pendingSetups = new HashMap<>();
    private final List<ShopInfrastructure> infrastructure = new ArrayList<>();

    /** Shop-owned fixtures. The v0.1.8 Currency Exchange Display kind is retained only for migration. */
    public record ShopInfrastructure(UUID shopId, UUID plotId, ResourceLocation dimension,
                                     BlockPos pos, String kind) {
        public ShopInfrastructure {
            pos = pos.immutable();
            kind = kind == null ? "unknown" : kind;
        }
    }

    public record PendingShopSetup(
            ResourceLocation dimension,
            UUID shopId,
            BlockPos firstCorner,
            boolean boundaryReady,
            int minX,
            int minZ,
            int maxX,
            int maxZ,
            long expiresAtGameTime
    ) {
        public PendingShopSetup {
            if (firstCorner != null) firstCorner = firstCorner.immutable();
        }

        public boolean hasFirstCorner() {
            return firstCorner != null;
        }
    }

    public static ShopSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(ShopSavedData::new, ShopSavedData::load, DataFixTypes.LEVEL),
                DATA_NAME
        );
    }

    public static ShopSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        ShopSavedData data = new ShopSavedData();
        ListTag savedShops = tag.getList("Shops", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedShops.size(); i++) {
            CompoundTag shopTag = savedShops.getCompound(i);
            data.shops.add(new ShopRecord(
                    shopTag.getUUID("Id"),
                    shopTag.getUUID("PlotId"),
                    shopTag.getUUID("Owner"),
                    ResourceLocation.parse(shopTag.getString("Dimension")),
                    new BlockPos(shopTag.getInt("BlockX"), shopTag.getInt("BlockY"), shopTag.getInt("BlockZ")),
                    shopTag.getString("Name"),
                    shopTag.getBoolean("BoundaryConfigured"),
                    shopTag.getInt("MinX"), shopTag.getInt("MinZ"),
                    shopTag.getInt("MaxX"), shopTag.getInt("MaxZ"),
                    shopTag.getLong("CreatedAtWorldTime")
            ));
        }

        ListTag savedInfrastructure = tag.getList("Infrastructure", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedInfrastructure.size(); i++) {
            CompoundTag fixtureTag = savedInfrastructure.getCompound(i);
            data.infrastructure.add(new ShopInfrastructure(
                    fixtureTag.getUUID("ShopId"), fixtureTag.getUUID("PlotId"),
                    ResourceLocation.parse(fixtureTag.getString("Dimension")),
                    new BlockPos(fixtureTag.getInt("X"), fixtureTag.getInt("Y"), fixtureTag.getInt("Z")),
                    fixtureTag.getString("Kind")
            ));
        }

        ListTag savedPending = tag.getList("PendingSetups", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedPending.size(); i++) {
            CompoundTag pendingTag = savedPending.getCompound(i);
            UUID player = pendingTag.getUUID("Player");
            BlockPos first = pendingTag.getBoolean("HasFirstCorner")
                    ? new BlockPos(pendingTag.getInt("FirstX"), pendingTag.getInt("FirstY"), pendingTag.getInt("FirstZ"))
                    : null;
            data.pendingSetups.put(player, new PendingShopSetup(
                    ResourceLocation.parse(pendingTag.getString("Dimension")),
                    pendingTag.getUUID("ShopId"),
                    first,
                    pendingTag.getBoolean("BoundaryReady"),
                    pendingTag.getInt("MinX"), pendingTag.getInt("MinZ"),
                    pendingTag.getInt("MaxX"), pendingTag.getInt("MaxZ"),
                    pendingTag.getLong("ExpiresAtGameTime")
            ));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("DataVersion", DATA_VERSION);
        ListTag savedShops = new ListTag();
        for (ShopRecord shop : shops) {
            CompoundTag shopTag = new CompoundTag();
            shopTag.putUUID("Id", shop.id());
            shopTag.putUUID("PlotId", shop.plotId());
            shopTag.putUUID("Owner", shop.owner());
            shopTag.putString("Dimension", shop.dimension().toString());
            shopTag.putInt("BlockX", shop.shopBlockPos().getX());
            shopTag.putInt("BlockY", shop.shopBlockPos().getY());
            shopTag.putInt("BlockZ", shop.shopBlockPos().getZ());
            shopTag.putString("Name", shop.name());
            shopTag.putBoolean("BoundaryConfigured", shop.boundaryConfigured());
            shopTag.putInt("MinX", shop.minX());
            shopTag.putInt("MinZ", shop.minZ());
            shopTag.putInt("MaxX", shop.maxX());
            shopTag.putInt("MaxZ", shop.maxZ());
            shopTag.putLong("CreatedAtWorldTime", shop.createdAtWorldTime());
            savedShops.add(shopTag);
        }
        tag.put("Shops", savedShops);

        ListTag savedInfrastructure = new ListTag();
        for (ShopInfrastructure fixture : infrastructure) {
            CompoundTag fixtureTag = new CompoundTag();
            fixtureTag.putUUID("ShopId", fixture.shopId());
            fixtureTag.putUUID("PlotId", fixture.plotId());
            fixtureTag.putString("Dimension", fixture.dimension().toString());
            fixtureTag.putInt("X", fixture.pos().getX());
            fixtureTag.putInt("Y", fixture.pos().getY());
            fixtureTag.putInt("Z", fixture.pos().getZ());
            fixtureTag.putString("Kind", fixture.kind());
            savedInfrastructure.add(fixtureTag);
        }
        tag.put("Infrastructure", savedInfrastructure);

        ListTag savedPending = new ListTag();
        for (Map.Entry<UUID, PendingShopSetup> entry : pendingSetups.entrySet()) {
            PendingShopSetup pending = entry.getValue();
            CompoundTag pendingTag = new CompoundTag();
            pendingTag.putUUID("Player", entry.getKey());
            pendingTag.putString("Dimension", pending.dimension().toString());
            pendingTag.putUUID("ShopId", pending.shopId());
            pendingTag.putBoolean("HasFirstCorner", pending.hasFirstCorner());
            if (pending.hasFirstCorner()) {
                pendingTag.putInt("FirstX", pending.firstCorner().getX());
                pendingTag.putInt("FirstY", pending.firstCorner().getY());
                pendingTag.putInt("FirstZ", pending.firstCorner().getZ());
            }
            pendingTag.putBoolean("BoundaryReady", pending.boundaryReady());
            pendingTag.putInt("MinX", pending.minX());
            pendingTag.putInt("MinZ", pending.minZ());
            pendingTag.putInt("MaxX", pending.maxX());
            pendingTag.putInt("MaxZ", pending.maxZ());
            pendingTag.putLong("ExpiresAtGameTime", pending.expiresAtGameTime());
            savedPending.add(pendingTag);
        }
        tag.put("PendingSetups", savedPending);
        return tag;
    }

    public Optional<ShopRecord> getShopAtBlock(ResourceLocation dimension, BlockPos pos) {
        return shops.stream().filter(shop -> shop.dimension().equals(dimension)
                && shop.shopBlockPos().equals(pos)).findFirst();
    }


    /** Finds the configured shop operating over a horizontal position in this dimension. */
    public Optional<ShopRecord> getShopContainingXZ(ResourceLocation dimension, int x, int z) {
        return shops.stream().filter(shop -> shop.dimension().equals(dimension) && shop.containsXZ(x, z)).findFirst();
    }

    public Optional<ShopRecord> getShopById(UUID id) {
        return shops.stream().filter(shop -> shop.id().equals(id)).findFirst();
    }

    public List<ShopRecord> getShops() {
        return List.copyOf(shops);
    }

    public boolean hasShopForPlot(UUID plotId) {
        return shops.stream().anyMatch(shop -> shop.plotId().equals(plotId));
    }

    public ShopRecord registerShop(ServerLevel level, LandPlot plot, BlockPos shopPos) {
        Optional<ShopRecord> existing = getShopAtBlock(level.dimension().location(), shopPos);
        if (existing.isPresent()) return existing.get();

        ShopRecord created = new ShopRecord(
                UUID.randomUUID(), plot.id(), plot.owner(), level.dimension().location(), shopPos,
                "Shop at " + shopPos.getX() + ", " + shopPos.getZ(), false,
                shopPos.getX(), shopPos.getZ(), shopPos.getX(), shopPos.getZ(), level.getGameTime()
        );
        shops.add(created);
        // Associate legacy fixture blocks discovered before a Shop Block existed with this new shop.
        for (int i = 0; i < infrastructure.size(); i++) {
            ShopInfrastructure fixture = infrastructure.get(i);
            if (fixture.shopId().equals(LEGACY_FIXTURE_SHOP_ID)
                    && fixture.plotId().equals(plot.id())
                    && fixture.dimension().equals(level.dimension().location())) {
                infrastructure.set(i, new ShopInfrastructure(created.id(), created.plotId(),
                        created.dimension(), fixture.pos(), fixture.kind()));
            }
        }
        setDirty();
        return created;
    }

    public boolean hasConfiguredBoundaryOverlap(ResourceLocation dimension, UUID exceptShopId,
                                                 int minX, int minZ, int maxX, int maxZ) {
        return shops.stream().anyMatch(shop -> shop.dimension().equals(dimension)
                && !shop.id().equals(exceptShopId)
                && shop.overlaps(minX, minZ, maxX, maxZ));
    }

    public Optional<ShopRecord> configureShop(UUID shopId, String name,
                                              int minX, int minZ, int maxX, int maxZ) {
        for (int i = 0; i < shops.size(); i++) {
            ShopRecord old = shops.get(i);
            if (!old.id().equals(shopId)) continue;
            ShopRecord updated = new ShopRecord(
                    old.id(), old.plotId(), old.owner(), old.dimension(), old.shopBlockPos(), name,
                    true, minX, minZ, maxX, maxZ, old.createdAtWorldTime()
            );
            shops.set(i, updated);
            setDirty();
            return Optional.of(updated);
        }
        return Optional.empty();
    }

    public Optional<ShopRecord> removeShopAtBlock(ResourceLocation dimension, BlockPos pos) {
        for (int i = 0; i < shops.size(); i++) {
            ShopRecord shop = shops.get(i);
            if (shop.dimension().equals(dimension) && shop.shopBlockPos().equals(pos)) {
                shops.remove(i);
                pendingSetups.values().removeIf(pending -> pending.shopId().equals(shop.id()));
                setDirty();
                return Optional.of(shop);
            }
        }
        return Optional.empty();
    }


    public void registerInfrastructure(ShopRecord shop, BlockPos pos, String kind) {
        addInfrastructure(shop.id(), shop.plotId(), shop.dimension(), pos, kind);
    }

    /** Tracks a pre-shop-system block discovered inside a claimed plot during world upgrade. */
    public void registerLegacyInfrastructure(LandPlot plot, ResourceLocation dimension, BlockPos pos, String kind) {
        addInfrastructure(LEGACY_FIXTURE_SHOP_ID, plot.id(), dimension, pos, kind);
    }

    private void addInfrastructure(UUID shopId, UUID plotId, ResourceLocation dimension, BlockPos pos, String kind) {
        boolean exists = infrastructure.stream().anyMatch(fixture ->
                fixture.dimension().equals(dimension) && fixture.pos().equals(pos));
        if (!exists) {
            infrastructure.add(new ShopInfrastructure(shopId, plotId, dimension, pos, kind));
            setDirty();
        }
    }

    /** Removes an installed fixture and cleans up a shop record left behind by a destroyed Shop Block. */
    public void removeInfrastructure(ServerLevel level, ResourceLocation dimension, BlockPos pos) {
        List<ShopInfrastructure> removed = infrastructure.stream()
                .filter(fixture -> fixture.dimension().equals(dimension) && fixture.pos().equals(pos))
                .toList();
        if (removed.isEmpty()) return;
        infrastructure.removeAll(removed);
        setDirty();

        for (ShopInfrastructure fixture : removed) {
            ShopRecord shop = getShopById(fixture.shopId()).orElse(null);
            if (shop != null && !hasInfrastructureForShop(shop.id())
                    && !level.getBlockState(shop.shopBlockPos()).is(ModBlocks.SHOP_BLOCK.get())) {
                removeShopAtBlock(shop.dimension(), shop.shopBlockPos());
            }
        }
    }

    public boolean hasInfrastructureForShop(UUID shopId) {
        // Exchange ATMs became independent world infrastructure in v0.1.9; legacy registry
        // entries must not keep a shop alive or block reclamation of its land.
        return infrastructure.stream().anyMatch(fixture -> fixture.shopId().equals(shopId)
                && !fixture.kind().equals("currency_exchange_display"));
    }

    public boolean hasInfrastructureKindForShop(UUID shopId, String kind) {
        return infrastructure.stream().anyMatch(fixture -> fixture.shopId().equals(shopId)
                && fixture.kind().equals(kind));
    }

    public boolean hasInfrastructureAt(UUID shopId, ResourceLocation dimension, BlockPos pos, String kind) {
        return infrastructure.stream().anyMatch(fixture -> fixture.shopId().equals(shopId)
                && fixture.dimension().equals(dimension) && fixture.pos().equals(pos)
                && fixture.kind().equals(kind));
    }

    public boolean hasInfrastructureForPlot(UUID plotId) {
        return infrastructure.stream().anyMatch(fixture -> fixture.plotId().equals(plotId)
                && !fixture.kind().equals("currency_exchange_display"));
    }

    public List<ShopInfrastructure> getInfrastructure() {
        return List.copyOf(infrastructure);
    }

    public Optional<PendingShopSetup> getPendingSetup(UUID player) {
        return Optional.ofNullable(pendingSetups.get(player));
    }

    public void startSetup(UUID player, ResourceLocation dimension, UUID shopId, long expiresAtGameTime) {
        pendingSetups.put(player, new PendingShopSetup(dimension, shopId, null, false,
                0, 0, 0, 0, expiresAtGameTime));
        setDirty();
    }

    public void setFirstCorner(UUID player, PendingShopSetup old, BlockPos firstCorner) {
        pendingSetups.put(player, new PendingShopSetup(old.dimension(), old.shopId(), firstCorner,
                false, 0, 0, 0, 0, old.expiresAtGameTime()));
        setDirty();
    }

    public void setProposedBoundary(UUID player, PendingShopSetup old,
                                    int minX, int minZ, int maxX, int maxZ) {
        pendingSetups.put(player, new PendingShopSetup(old.dimension(), old.shopId(), old.firstCorner(),
                true, minX, minZ, maxX, maxZ, old.expiresAtGameTime()));
        setDirty();
    }

    public void clearPendingSetup(UUID player) {
        if (pendingSetups.remove(player) != null) setDirty();
    }
}
