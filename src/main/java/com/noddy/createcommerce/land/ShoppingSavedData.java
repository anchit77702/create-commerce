package com.noddy.createcommerce.land;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Persistent, per-customer shopping sessions and cart lines. Checkout is handled by CheckoutService. */
public final class ShoppingSavedData extends SavedData {
    private static final String DATA_NAME = "create_commerce_shopping";
    private static final int MAX_LINES = 54;
    private static final int MAX_QUANTITY = 9_999;
    private static final long MAX_PRICE = 1_000_000_000L;

    private final Map<UUID, ShoppingSession> sessions = new HashMap<>();

    public static final class CartLine {
        private final BlockPos displayPos;
        private ItemStack product;
        private int quantity;
        private long lockedUnitPrice;

        public CartLine(BlockPos displayPos, ItemStack product, int quantity, long lockedUnitPrice) {
            this.displayPos = displayPos.immutable();
            this.product = product.copyWithCount(1);
            this.quantity = quantity;
            this.lockedUnitPrice = lockedUnitPrice;
        }

        public BlockPos displayPos() { return displayPos; }
        public ItemStack product() { return product.copy(); }
        public int quantity() { return quantity; }
        public long lockedUnitPrice() { return lockedUnitPrice; }
        public long lineTotal() { return Math.multiplyExact((long) quantity, lockedUnitPrice); }

        private void add(int amount) { quantity = Math.min(MAX_QUANTITY, quantity + amount); }
        private void setQuantity(int amount) { quantity = amount; }
        private void refresh(ItemStack newProduct, long newPrice) {
            product = newProduct.copyWithCount(1);
            lockedUnitPrice = newPrice;
        }
    }

    public static final class ShoppingSession {
        private final UUID customer;
        private final UUID shopId;
        private final ResourceLocation dimension;
        private final BlockPos shopBlockPos;
        private final String shopName;
        private final long createdAtGameTime;
        private final List<CartLine> lines = new ArrayList<>();

        private ShoppingSession(UUID customer, UUID shopId, ResourceLocation dimension,
                                BlockPos shopBlockPos, String shopName, long createdAtGameTime) {
            this.customer = customer;
            this.shopId = shopId;
            this.dimension = dimension;
            this.shopBlockPos = shopBlockPos.immutable();
            this.shopName = shopName;
            this.createdAtGameTime = createdAtGameTime;
        }

        public UUID customer() { return customer; }
        public UUID shopId() { return shopId; }
        public ResourceLocation dimension() { return dimension; }
        public BlockPos shopBlockPos() { return shopBlockPos; }
        public String shopName() { return shopName; }
        public long createdAtGameTime() { return createdAtGameTime; }
        public List<CartLine> lines() { return List.copyOf(lines); }
    }

    public static ShoppingSavedData get(ServerLevel level) {
        return get(level.getServer());
    }

    public static ShoppingSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(ShoppingSavedData::new, ShoppingSavedData::load, DataFixTypes.LEVEL), DATA_NAME);
    }

    public static ShoppingSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        ShoppingSavedData data = new ShoppingSavedData();
        ListTag savedSessions = tag.getList("Sessions", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedSessions.size(); i++) {
            CompoundTag sessionTag = savedSessions.getCompound(i);
            UUID customer = sessionTag.getUUID("Customer");
            ShoppingSession session = new ShoppingSession(
                    customer,
                    sessionTag.getUUID("ShopId"),
                    ResourceLocation.parse(sessionTag.getString("Dimension")),
                    new BlockPos(sessionTag.getInt("ShopX"), sessionTag.getInt("ShopY"), sessionTag.getInt("ShopZ")),
                    sessionTag.getString("ShopName"),
                    sessionTag.getLong("CreatedAtGameTime"));
            ListTag savedLines = sessionTag.getList("Lines", Tag.TAG_COMPOUND);
            for (int j = 0; j < Math.min(savedLines.size(), MAX_LINES); j++) {
                CompoundTag lineTag = savedLines.getCompound(j);
                ItemStack product = ItemStack.parseOptional(registries, lineTag.getCompound("Product"));
                if (product.isEmpty()) continue;
                int quantity = Math.max(1, Math.min(MAX_QUANTITY, lineTag.getInt("Quantity")));
                long price = Math.max(0L, Math.min(MAX_PRICE, lineTag.getLong("LockedUnitPrice")));
                session.lines.add(new CartLine(
                        BlockPos.of(lineTag.getLong("DisplayPos")), product, quantity, price));
            }
            data.sessions.put(customer, session);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag savedSessions = new ListTag();
        for (ShoppingSession session : sessions.values()) {
            CompoundTag sessionTag = new CompoundTag();
            sessionTag.putUUID("Customer", session.customer);
            sessionTag.putUUID("ShopId", session.shopId);
            sessionTag.putString("Dimension", session.dimension.toString());
            sessionTag.putInt("ShopX", session.shopBlockPos.getX());
            sessionTag.putInt("ShopY", session.shopBlockPos.getY());
            sessionTag.putInt("ShopZ", session.shopBlockPos.getZ());
            sessionTag.putString("ShopName", session.shopName);
            sessionTag.putLong("CreatedAtGameTime", session.createdAtGameTime);
            ListTag savedLines = new ListTag();
            for (CartLine line : session.lines) {
                CompoundTag lineTag = new CompoundTag();
                lineTag.putLong("DisplayPos", line.displayPos.asLong());
                lineTag.put("Product", line.product.save(registries));
                lineTag.putInt("Quantity", line.quantity);
                lineTag.putLong("LockedUnitPrice", line.lockedUnitPrice);
                savedLines.add(lineTag);
            }
            sessionTag.put("Lines", savedLines);
            savedSessions.add(sessionTag);
        }
        tag.putInt("DataVersion", 1);
        tag.put("Sessions", savedSessions);
        return tag;
    }

    public Optional<ShoppingSession> getSession(UUID customer) {
        return Optional.ofNullable(sessions.get(customer));
    }

    public ShoppingSession createSession(UUID customer, ShopRecord shop, long gameTime) {
        ShoppingSession session = new ShoppingSession(customer, shop.id(), shop.dimension(),
                shop.shopBlockPos(), shop.name(), gameTime);
        sessions.put(customer, session);
        setDirty();
        return session;
    }

    public AddResult addProduct(UUID customer, BlockPos displayPos, ItemStack product, int amount, long price) {
        ShoppingSession session = sessions.get(customer);
        if (session == null) return AddResult.NO_SESSION;
        if (product.isEmpty() || amount < 1 || price < 1L || price > MAX_PRICE) return AddResult.INVALID_PRODUCT;
        for (CartLine line : session.lines) {
            if (line.displayPos.equals(displayPos)
                    && ItemStack.isSameItemSameComponents(line.product, product)) {
                if (line.quantity + amount > MAX_QUANTITY) return AddResult.QUANTITY_LIMIT;
                line.add(amount); // Preserve the price locked by the first addition.
                setDirty();
                return AddResult.ADDED;
            }
        }
        if (session.lines.size() >= MAX_LINES) return AddResult.LINE_LIMIT;
        if (amount > MAX_QUANTITY) return AddResult.QUANTITY_LIMIT;
        session.lines.add(new CartLine(displayPos, product, amount, price));
        setDirty();
        return AddResult.ADDED;
    }

    public boolean setQuantity(UUID customer, int oneBasedLine, int quantity) {
        ShoppingSession session = sessions.get(customer);
        if (session == null || oneBasedLine < 1 || oneBasedLine > session.lines.size()
                || quantity < 1 || quantity > MAX_QUANTITY) return false;
        session.lines.get(oneBasedLine - 1).setQuantity(quantity);
        setDirty();
        return true;
    }

    public boolean removeLine(UUID customer, int oneBasedLine) {
        ShoppingSession session = sessions.get(customer);
        if (session == null || oneBasedLine < 1 || oneBasedLine > session.lines.size()) return false;
        session.lines.remove(oneBasedLine - 1);
        setDirty();
        return true;
    }

    public boolean refreshLine(UUID customer, int oneBasedLine, ItemStack product, long price) {
        ShoppingSession session = sessions.get(customer);
        if (session == null || oneBasedLine < 1 || oneBasedLine > session.lines.size()
                || product.isEmpty() || price < 1L || price > MAX_PRICE) return false;
        session.lines.get(oneBasedLine - 1).refresh(product, price);
        setDirty();
        return true;
    }

    /** Clears purchased lines while retaining the customer's shop session for collection/re-shopping. */
    public void clearLines(UUID customer) {
        ShoppingSession session = sessions.get(customer);
        if (session != null && !session.lines.isEmpty()) {
            session.lines.clear();
            setDirty();
        }
    }

    public void clearSession(UUID customer) {
        if (sessions.remove(customer) != null) setDirty();
    }

    public enum AddResult { ADDED, NO_SESSION, INVALID_PRODUCT, LINE_LIMIT, QUANTITY_LIMIT }
}
