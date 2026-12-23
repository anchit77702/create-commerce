package com.noddy.createcommerce.event;

import com.noddy.createcommerce.CreateCommerce;
import com.noddy.createcommerce.economy.EconomySavedData;
import com.noddy.createcommerce.land.ShopSavedData;
import com.noddy.createcommerce.registry.ModBlocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Records persistent server membership and migrates old per-shop exchange displays to world ATMs. */
@EventBusSubscriber(modid = CreateCommerce.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class EconomyEvents {
    private static final Logger LOGGER = LoggerFactory.getLogger(CreateCommerce.MOD_ID);
    private EconomyEvents() { }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.getServer() == null) return;
        MinecraftServer server = player.getServer();
        EconomySavedData data = EconomySavedData.get(player.serverLevel());

        scanExistingMemberFiles(server, data);
        data.registerMember(player.getUUID());
        migrateLegacyExchangeDisplays(server, data, player);
    }

    /** Existing playerdata files count even when those players are offline during this login. */
    private static void scanExistingMemberFiles(MinecraftServer server, EconomySavedData data) {
        if (data.isPlayerDataScanned()) return;
        Path playerData = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        try {
            if (Files.isDirectory(playerData)) {
                try (Stream<Path> files = Files.list(playerData)) {
                    files.filter(Files::isRegularFile).forEach(path -> {
                        String filename = path.getFileName().toString();
                        if (!filename.endsWith(".dat")) return;
                        String uuidText = filename.substring(0, filename.length() - 4);
                        try { data.registerMember(UUID.fromString(uuidText)); }
                        catch (IllegalArgumentException ignored) { /* Ignore legacy/non-UUID player filenames. */ }
                    });
                }
            }
            data.markPlayerDataScanned();
        } catch (IOException exception) {
            // Do not mark complete; the next login will retry instead of silently undercounting members.
            LOGGER.warn("Could not scan playerdata for offline Create: Commerce members; scan will retry on the next login.", exception);
        }
    }

    /** v0.1.8 stored exchange displays as shop fixtures. Preserve those physical machines when upgrading. */
    private static void migrateLegacyExchangeDisplays(MinecraftServer server, EconomySavedData data, ServerPlayer player) {
        if (data.areLegacyStationsMigrated()) return;
        int migrated = 0;
        int duplicates = 0;
        for (ServerLevel level : server.getAllLevels()) {
            for (ShopSavedData.ShopInfrastructure fixture : ShopSavedData.get(level).getInfrastructure()) {
                if (!fixture.kind().equals("currency_exchange_display")) continue;
                // If the relevant chunk is already loaded, discard stale registry entries whose block is gone.
                if (level.hasChunkAt(fixture.pos())
                        && !level.getBlockState(fixture.pos()).is(ModBlocks.CURRENCY_EXCHANGE_DISPLAY.get())) continue;
                if (data.registerLegacyExchangeStation(fixture.dimension(), fixture.pos())) migrated++;
                else duplicates++;
            }
        }
        data.markLegacyStationsMigrated();
        if (migrated > 0) player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "Migrated " + migrated + " legacy Exchange ATM(s) to independent world infrastructure."));
        if (duplicates > 0) player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                duplicates + " old duplicate Exchange ATM(s) were deactivated because only one ATM is allowed per 1,000 x 1,000 area. Keep the first registered ATM or move a duplicate to an unused area."));
    }
}
