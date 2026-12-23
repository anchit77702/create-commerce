package com.noddy.createcommerce.land;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** Persistent registration for one physical Shop Block and its operating footprint. */
public record ShopRecord(
        UUID id,
        UUID plotId,
        UUID owner,
        ResourceLocation dimension,
        BlockPos shopBlockPos,
        String name,
        boolean boundaryConfigured,
        int minX,
        int minZ,
        int maxX,
        int maxZ,
        long createdAtWorldTime
) {
    public ShopRecord {
        shopBlockPos = shopBlockPos.immutable();
        name = name == null || name.isBlank() ? "Unconfigured Shop" : name;
    }

    public boolean containsXZ(int x, int z) {
        return boundaryConfigured && x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    public boolean overlaps(int otherMinX, int otherMinZ, int otherMaxX, int otherMaxZ) {
        return boundaryConfigured
                && minX <= otherMaxX && maxX >= otherMinX
                && minZ <= otherMaxZ && maxZ >= otherMinZ;
    }
}
