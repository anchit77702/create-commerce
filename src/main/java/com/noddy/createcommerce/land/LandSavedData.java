package com.noddy.createcommerce.land;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class LandSavedData extends SavedData {
    private static final String DATA_NAME = "create_commerce_land";

    // Private quotas are calculated per fixed 1,000 x 1,000 grid cell. Claims may cross cell boundaries;
    // only the area inside each cell is charged to that cell, and the plot counts in each cell it touches.
    public static final int REGION_SIZE = 1_000;
    public static final int MAX_PLOTS_PER_REGION = 3;
    public static final int MAX_PRIVATE_SIDE_EQUIVALENT_PER_REGION = 300;
    // The quota figure is a square footprint: 300 x 300 = 90,000 actual block positions.
    public static final long MAX_PRIVATE_AREA_PER_REGION = 300L * 300L;
    public static final int MIN_SIDE_LENGTH = 8;
    public static final int MAX_SIDE_LENGTH = 128;

    private final List<LandPlot> plots = new ArrayList<>();
    private final Map<UUID, PendingSelection> pendingSelections = new HashMap<>();
    private final Map<UUID, PendingNormalisation> pendingNormalisations = new HashMap<>();

    public record PendingSelection(ResourceLocation dimension, BlockPos firstCorner) { }
    public record PendingNormalisation(ResourceLocation dimension, BlockPos normaliserPos,
                                       UUID plotId, long expiresAtGameTime) { }

    public static LandSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(LandSavedData::new, LandSavedData::load, DataFixTypes.LEVEL),
                DATA_NAME
        );
    }

    public static LandSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        LandSavedData data = new LandSavedData();
        ListTag savedPlots = tag.getList("Plots", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedPlots.size(); i++) {
            CompoundTag plotTag = savedPlots.getCompound(i);
            ResourceLocation dimension = ResourceLocation.parse(plotTag.getString("Dimension"));
            data.plots.add(new LandPlot(
                    plotTag.getUUID("Id"),
                    dimension,
                    plotTag.getUUID("Owner"),
                    plotTag.getInt("MinX"),
                    plotTag.getInt("MinZ"),
                    plotTag.getInt("MaxX"),
                    plotTag.getInt("MaxZ"),
                    plotTag.getLong("Area"),
                    plotTag.getLong("OriginalCiviumCost"),
                    plotTag.getLong("CreatedAtWorldTime")
            ));
        }

        ListTag savedSelections = tag.getList("PendingSelections", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedSelections.size(); i++) {
            CompoundTag selectionTag = savedSelections.getCompound(i);
            UUID player = selectionTag.getUUID("Player");
            ResourceLocation dimension = ResourceLocation.parse(selectionTag.getString("Dimension"));
            BlockPos pos = new BlockPos(selectionTag.getInt("X"), selectionTag.getInt("Y"), selectionTag.getInt("Z"));
            data.pendingSelections.put(player, new PendingSelection(dimension, pos));
        }

        ListTag savedNormalisations = tag.getList("PendingNormalisations", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedNormalisations.size(); i++) {
            CompoundTag normalisationTag = savedNormalisations.getCompound(i);
            UUID player = normalisationTag.getUUID("Player");
            ResourceLocation dimension = ResourceLocation.parse(normalisationTag.getString("Dimension"));
            BlockPos pos = new BlockPos(normalisationTag.getInt("X"), normalisationTag.getInt("Y"), normalisationTag.getInt("Z"));
            UUID plotId = normalisationTag.getUUID("PlotId");
            long expiresAt = normalisationTag.getLong("ExpiresAtGameTime");
            data.pendingNormalisations.put(player,
                    new PendingNormalisation(dimension, pos, plotId, expiresAt));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("DataVersion", 2);
        ListTag savedPlots = new ListTag();
        for (LandPlot plot : plots) {
            CompoundTag plotTag = new CompoundTag();
            plotTag.putUUID("Id", plot.id());
            plotTag.putString("Dimension", plot.dimension().toString());
            plotTag.putUUID("Owner", plot.owner());
            plotTag.putInt("MinX", plot.minX());
            plotTag.putInt("MinZ", plot.minZ());
            plotTag.putInt("MaxX", plot.maxX());
            plotTag.putInt("MaxZ", plot.maxZ());
            plotTag.putLong("Area", plot.area());
            plotTag.putLong("OriginalCiviumCost", plot.originalCiviumCost());
            plotTag.putLong("CreatedAtWorldTime", plot.createdAtWorldTime());
            savedPlots.add(plotTag);
        }
        tag.put("Plots", savedPlots);

        ListTag savedSelections = new ListTag();
        for (Map.Entry<UUID, PendingSelection> entry : pendingSelections.entrySet()) {
            CompoundTag selectionTag = new CompoundTag();
            selectionTag.putUUID("Player", entry.getKey());
            selectionTag.putString("Dimension", entry.getValue().dimension().toString());
            selectionTag.putInt("X", entry.getValue().firstCorner().getX());
            selectionTag.putInt("Y", entry.getValue().firstCorner().getY());
            selectionTag.putInt("Z", entry.getValue().firstCorner().getZ());
            savedSelections.add(selectionTag);
        }
        tag.put("PendingSelections", savedSelections);

        ListTag savedNormalisations = new ListTag();
        for (Map.Entry<UUID, PendingNormalisation> entry : pendingNormalisations.entrySet()) {
            CompoundTag normalisationTag = new CompoundTag();
            normalisationTag.putUUID("Player", entry.getKey());
            normalisationTag.putString("Dimension", entry.getValue().dimension().toString());
            normalisationTag.putInt("X", entry.getValue().normaliserPos().getX());
            normalisationTag.putInt("Y", entry.getValue().normaliserPos().getY());
            normalisationTag.putInt("Z", entry.getValue().normaliserPos().getZ());
            normalisationTag.putUUID("PlotId", entry.getValue().plotId());
            normalisationTag.putLong("ExpiresAtGameTime", entry.getValue().expiresAtGameTime());
            savedNormalisations.add(normalisationTag);
        }
        tag.put("PendingNormalisations", savedNormalisations);
        return tag;
    }

    public Optional<PendingSelection> getPendingSelection(UUID player) {
        return Optional.ofNullable(pendingSelections.get(player));
    }

    public void setPendingSelection(UUID player, ResourceLocation dimension, BlockPos firstCorner) {
        pendingSelections.put(player, new PendingSelection(dimension, firstCorner.immutable()));
        setDirty();
    }

    public void clearPendingSelection(UUID player) {
        if (pendingSelections.remove(player) != null) {
            setDirty();
        }
    }

    public Optional<PendingNormalisation> getPendingNormalisation(UUID player) {
        return Optional.ofNullable(pendingNormalisations.get(player));
    }

    public void setPendingNormalisation(UUID player, ResourceLocation dimension, BlockPos normaliserPos,
                                        UUID plotId, long expiresAtGameTime) {
        pendingNormalisations.put(player, new PendingNormalisation(
                dimension, normaliserPos.immutable(), plotId, expiresAtGameTime));
        setDirty();
    }

    public void clearPendingNormalisation(UUID player) {
        if (pendingNormalisations.remove(player) != null) {
            setDirty();
        }
    }

    /** Removes a private claim only when its recorded owner matches. */
    public Optional<LandPlot> removePrivateClaim(UUID plotId, UUID owner) {
        for (int i = 0; i < plots.size(); i++) {
            LandPlot plot = plots.get(i);
            if (plot.id().equals(plotId) && plot.owner().equals(owner)) {
                plots.remove(i);
                setDirty();
                return Optional.of(plot);
            }
        }
        return Optional.empty();
    }

    /** Restores a claim after a failed payment commit; it is idempotent by plot ID. */
    public void restorePrivateClaim(LandPlot plot) {
        boolean alreadyPresent = plots.stream().anyMatch(existing -> existing.id().equals(plot.id()));
        if (!alreadyPresent) {
            plots.add(plot);
            setDirty();
        }
    }

    /** Returns an empty string when the proposed claim is valid; otherwise a player-facing reason. */
    public String validatePrivateClaim(ResourceLocation dimension, UUID owner, BlockPos a, BlockPos b) {
        int minX = Math.min(a.getX(), b.getX());
        int maxX = Math.max(a.getX(), b.getX());
        int minZ = Math.min(a.getZ(), b.getZ());
        int maxZ = Math.max(a.getZ(), b.getZ());

        int width = maxX - minX + 1;
        int depth = maxZ - minZ + 1;
        if (width < MIN_SIDE_LENGTH || depth < MIN_SIDE_LENGTH) {
            return "A private Shop Land plot must be at least 8 x 8 blocks.";
        }
        if (width > MAX_SIDE_LENGTH || depth > MAX_SIDE_LENGTH) {
            return "A private Shop Land plot cannot exceed 128 blocks on either side.";
        }

        // Claims may cross a quota-grid boundary. Each 1,000 x 1,000 cell is
        // charged only for the part of the rectangle that lies inside that cell.
        // A plot counts toward the three-plot limit in every cell it touches.
        for (LandPlot plot : plots) {
            if (plot.dimension().equals(dimension) && plot.overlaps(minX, minZ, maxX, maxZ)) {
                return "This area overlaps an existing registered land claim.";
            }
        }

        long regionMinX = Math.floorDiv((long) minX, REGION_SIZE);
        long regionMaxX = Math.floorDiv((long) maxX, REGION_SIZE);
        long regionMinZ = Math.floorDiv((long) minZ, REGION_SIZE);
        long regionMaxZ = Math.floorDiv((long) maxZ, REGION_SIZE);

        for (long regionX = regionMinX; regionX <= regionMaxX; regionX++) {
            for (long regionZ = regionMinZ; regionZ <= regionMaxZ; regionZ++) {
                long proposedAreaInRegion = areaInsideRegion(
                        minX, minZ, maxX, maxZ, regionX, regionZ);
                int existingPlotCount = 0;
                long existingArea = 0L;

                for (LandPlot plot : plots) {
                    if (!plot.owner().equals(owner) || !plot.dimension().equals(dimension)) {
                        continue;
                    }
                    long plotAreaInRegion = areaInsideRegion(
                            plot.minX(), plot.minZ(), plot.maxX(), plot.maxZ(), regionX, regionZ);
                    if (plotAreaInRegion > 0L) {
                        existingPlotCount++;
                        existingArea += plotAreaInRegion;
                    }
                }

                if (existingPlotCount >= MAX_PLOTS_PER_REGION) {
                    return "Your private Shop Land quota in this 1,000 x 1,000 region is full (3 plots maximum).";
                }
                if (existingArea + proposedAreaInRegion > MAX_PRIVATE_AREA_PER_REGION) {
                    return "This plot would exceed your " + MAX_PRIVATE_SIDE_EQUIVALENT_PER_REGION + " x "
                            + MAX_PRIVATE_SIDE_EQUIVALENT_PER_REGION + "-block private land allowance ("
                            + MAX_PRIVATE_AREA_PER_REGION + " actual blocks) in a 1,000 x 1,000 region.";
                }
            }
        }
        return "";
    }

    public LandPlot createPrivateClaim(ServerLevel level, UUID owner, BlockPos a, BlockPos b) {
        int minX = Math.min(a.getX(), b.getX());
        int maxX = Math.max(a.getX(), b.getX());
        int minZ = Math.min(a.getZ(), b.getZ());
        int maxZ = Math.max(a.getZ(), b.getZ());
        long area = (long) (maxX - minX + 1) * (maxZ - minZ + 1);
        LandPlot plot = new LandPlot(
                UUID.randomUUID(), level.dimension().location(), owner,
                minX, minZ, maxX, maxZ, area, area, level.getGameTime()
        );
        plots.add(plot);
        setDirty();
        return plot;
    }

    public Optional<LandPlot> getPlotAt(ResourceLocation dimension, int x, int z) {
        return plots.stream()
                .filter(plot -> plot.dimension().equals(dimension) && plot.containsXZ(x, z))
                .findFirst();
    }

    public List<LandPlot> getPlots() {
        return List.copyOf(plots);
    }

    /** Counts the inclusive rectangle area that falls inside one quota cell. */
    private static long areaInsideRegion(int minX, int minZ, int maxX, int maxZ,
                                         long regionX, long regionZ) {
        long cellMinX = regionX * REGION_SIZE;
        long cellMaxX = cellMinX + REGION_SIZE - 1L;
        long cellMinZ = regionZ * REGION_SIZE;
        long cellMaxZ = cellMinZ + REGION_SIZE - 1L;

        long overlapMinX = Math.max((long) minX, cellMinX);
        long overlapMaxX = Math.min((long) maxX, cellMaxX);
        long overlapMinZ = Math.max((long) minZ, cellMinZ);
        long overlapMaxZ = Math.min((long) maxZ, cellMaxZ);

        if (overlapMinX > overlapMaxX || overlapMinZ > overlapMaxZ) {
            return 0L;
        }
        return (overlapMaxX - overlapMinX + 1L) * (overlapMaxZ - overlapMinZ + 1L);
    }
}
