package com.noddy.createcommerce.land;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

public record LandPlot(
        UUID id,
        ResourceLocation dimension,
        UUID owner,
        int minX,
        int minZ,
        int maxX,
        int maxZ,
        long area,
        long originalCiviumCost,
        long createdAtWorldTime
) {
    public boolean containsXZ(int x, int z) {
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    public boolean overlaps(int otherMinX, int otherMinZ, int otherMaxX, int otherMaxZ) {
        return minX <= otherMaxX && maxX >= otherMinX && minZ <= otherMaxZ && maxZ >= otherMinZ;
    }

    public BlockPos northWestCorner() {
        return new BlockPos(minX, 0, minZ);
    }
}
