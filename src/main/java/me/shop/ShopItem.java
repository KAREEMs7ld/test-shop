package me.shop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One product in a shop category, parsed from shop.yml. */
public class ShopItem {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    /** PDC key holding the epoch-millis moment a timed item (e.g. Crystal Axe) stops working. */
    public static final NamespacedKey EXPIRES = java.util.Objects.requireNonNull(NamespacedKey.fromString("shop:expires"));

    public final Material material;
    public final EntityType entity;   // only for spawners
    public final String name;         // MiniMessage, may be null
    public final double money;
    public final double shards;
    public final double giveShards;   // > 0 means "this product gives shards instead of an item"
    public final List<String> lore;               // MiniMessage lines, may be empty
    public final Map<String, Integer> enchants;   // enchantment key -> level
    public final boolean unbreakable;
    public final double durationHours;            // > 0: the item disappears this many hours after purchase
    public final String itemModel;                // optional resource-pack model, e.g. "mypack:crystal_axe"
    public final boolean single;                  // always buy exactly 1 per click

    private ShopItem(Material material, EntityType entity, String name, double money, double shards, double giveShards,
                     List<String> lore, Map<String, Integer> enchants, boolean unbreakable, double durationHours,
                     String itemModel, boolean single) {
        this.material = material;
        this.entity = entity;
        this.name = name;
        this.money = money;
        this.shards = shards;
        this.giveShards = giveShards;
        this.lore = lore;
        this.enchants = enchants;
        this.unbreakable = unbreakable;
        this.durationHours = durationHours;
        this.itemModel = itemModel;
        this.single = single;
    }

    /** Returns null if the entry is invalid. */
    public static ShopItem parse(ConfigurationSection items, String key) {
        if (items == null) return null;

        if (items.isConfigurationSection(key)) {
            ConfigurationSection s = items.getConfigurationSection(key);
            Material mat = Material.matchMaterial(s.getString("material", key));
            if (mat == null || !mat.isItem()) return null;
            EntityType ent = null;
            String e = s.getString("entity");
            if (e != null) {
                try {
                    ent = EntityType.valueOf(e.toUpperCase());
                } catch (IllegalArgumentException ex) {
                    return null;
                }
            }
            Map<String, Integer> ench = new LinkedHashMap<>();
            ConfigurationSection es = s.getConfigurationSection("enchants");
            if (es != null) for (String k : es.getKeys(false)) ench.put(k.toLowerCase(), es.getInt(k, 1));
            return new ShopItem(mat, ent, s.getString("name"),
                    s.getDouble("money"), s.getDouble("shards"), s.getDouble("give-shards"),
                    s.getStringList("lore"), ench, s.getBoolean("unbreakable", false),
                    s.getDouble("duration-hours", 0), s.getString("item-model"), s.getBoolean("single", false));
        }

        Material mat = Material.matchMaterial(key);
        if (mat == null || !mat.isItem()) return null;
        return new ShopItem(mat, null, null, items.getDouble(key), 0, 0,
                List.of(), Map.of(), false, 0, null, false);
    }

    /** Priced in BOTH money and shards = the player pays with ONE of them (their choice), never both. */
    public boolean either() {
        return money > 0 && shards > 0 && !givesShards();
    }

    public boolean givesShards() {
        return giveShards > 0;
    }

    public String displayName() {
        if (name != null) return name;
        if (entity != null) return pretty(entity.name()) + " Spawner";
        return pretty(material.name());
    }

    /** The item the player receives (or the icon shown in the menu). */
    public ItemStack create(int amount) {
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();

        if (material == Material.SPAWNER && entity != null && meta instanceof BlockStateMeta bsm
                && bsm.getBlockState() instanceof CreatureSpawner cs) {
            cs.setSpawnedType(entity);
            bsm.setBlockState(cs);
        }
        if (name != null || entity != null) {
            meta.displayName(MM.deserialize(name != null ? name : "<white>" + displayName())
                    .decoration(TextDecoration.ITALIC, false));
        }
        if (!lore.isEmpty()) {
            List<Component> lines = new ArrayList<>();
            for (String l : lore) lines.add(MM.deserialize(l).decoration(TextDecoration.ITALIC, false));
            meta.lore(lines);
        }
        for (Map.Entry<String, Integer> en : enchants.entrySet()) {
            Enchantment enchantment = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(en.getKey()));
            if (enchantment != null) meta.addEnchant(enchantment, en.getValue(), true);
        }
        if (unbreakable) meta.setUnbreakable(true);
        if (itemModel != null && !itemModel.isBlank()) {
            NamespacedKey model = NamespacedKey.fromString(itemModel.toLowerCase());
            if (model != null) meta.setItemModel(model);
        }
        if (durationHours > 0) {
            long expires = System.currentTimeMillis() + (long) (durationHours * 3_600_000L);
            meta.getPersistentDataContainer().set(EXPIRES, PersistentDataType.LONG, expires);
        }
        item.setItemMeta(meta);
        return item;
    }

    public static String pretty(String enumName) {
        String s = enumName.toLowerCase().replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
