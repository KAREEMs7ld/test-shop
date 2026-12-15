package me.shop;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Buy orders ("I want 64 ender pearls, I pay $30 each"), stored in orders.yml.
 * The buyer's money is taken when the order is created (escrow) and paid out to whoever fills it.
 */
public class OrderBook {

    public static class Order {
        public final String id;
        public final UUID owner;
        public final String ownerName;
        public final Material material;
        public final double price;      // per item
        public final int total;         // what was ordered
        public final long created;
        public int remaining;           // still wanted
        public int stored;              // delivered by sellers, not claimed by the buyer yet

        public Order(String id, UUID owner, String ownerName, Material material, double price,
                     int total, int remaining, int stored, long created) {
            this.id = id;
            this.owner = owner;
            this.ownerName = ownerName;
            this.material = material;
            this.price = price;
            this.total = total;
            this.remaining = remaining;
            this.stored = stored;
            this.created = created;
        }
    }

    private final ShopPlugin plugin;
    private final File file;
    private final Map<String, Order> orders = new LinkedHashMap<>();

    public OrderBook(ShopPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "orders.yml");
        load();
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = y.getConfigurationSection("orders");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) continue;
            Material mat = Material.matchMaterial(s.getString("material", ""));
            String owner = s.getString("owner");
            if (mat == null || owner == null) continue;
            try {
                orders.put(id, new Order(id, UUID.fromString(owner), s.getString("owner-name", "?"), mat,
                        s.getDouble("price"), s.getInt("total"), s.getInt("remaining"), s.getInt("stored"),
                        s.getLong("created")));
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Bad order in orders.yml: " + id);
            }
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Order o : orders.values()) {
            String p = "orders." + o.id + ".";
            y.set(p + "owner", o.owner.toString());
            y.set(p + "owner-name", o.ownerName);
            y.set(p + "material", o.material.name());
            y.set(p + "price", o.price);
            y.set(p + "total", o.total);
            y.set(p + "remaining", o.remaining);
            y.set(p + "stored", o.stored);
            y.set(p + "created", o.created);
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save orders.yml: " + e.getMessage());
        }
    }

    public void add(Order o) {
        orders.put(o.id, o);
        save();
    }

    public Order get(String id) {
        return orders.get(id);
    }

    public void remove(String id) {
        if (orders.remove(id) != null) save();
    }

    /** An order with nothing left to buy and nothing left to claim is deleted. */
    public void cleanup(Order o) {
        if (o.remaining <= 0 && o.stored <= 0) orders.remove(o.id);
        save();
    }

    /** Orders that still want items, newest first. */
    public List<Order> open() {
        List<Order> out = new ArrayList<>();
        for (Order o : orders.values()) if (o.remaining > 0) out.add(o);
        out.sort(Comparator.comparingLong((Order o) -> o.created).reversed());
        return out;
    }

    /** Every order of one player (also finished ones with items to claim), newest first. */
    public List<Order> byPlayer(UUID id) {
        List<Order> out = new ArrayList<>();
        for (Order o : orders.values()) if (o.owner.equals(id)) out.add(o);
        out.sort(Comparator.comparingLong((Order o) -> o.created).reversed());
        return out;
    }

    public int countBy(UUID id) {
        return byPlayer(id).size();
    }
}
