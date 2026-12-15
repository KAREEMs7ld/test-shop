package me.shop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** Shop GUI: empty top row, centered item rows (7 per row), empty bottom row with Back/Info. category == null means the main menu. */
public class ShopMenu implements InventoryHolder {

    private static final int MAX_ITEMS = 28;
    private static final int PER_ROW = 7;      // columns 1..7 of each row, one empty slot on each side
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final ShopPlugin plugin;
    private final String category;
    private final boolean shardShop;   // /shardshop: one flat menu, items paid with shards
    private final Inventory inventory;
    private final int itemCount;
    private final int[] slots;   // slots[i] = inventory slot of the i-th entry
    private final int backSlot;
    private final int infoSlot;

    public ShopMenu(ShopPlugin plugin, String category) {
        this(plugin, category, false);
    }

    /** The /shardshop menu. */
    public static ShopMenu shardShop(ShopPlugin plugin) {
        return new ShopMenu(plugin, null, true);
    }

    private ShopMenu(ShopPlugin plugin, String category, boolean shardShop) {
        this.plugin = plugin;
        this.category = category;
        this.shardShop = shardShop;

        String title = shardShop
                ? plugin.shopConfig().getString("shardshop.title", "Shard Shop")
                : category == null
                ? plugin.shopConfig().getString("main-title", "Shop")
                : plugin.shopConfig().getString("categories." + category + ".title", category + " - shop");
        ConfigurationSection sec = section();
        this.itemCount = sec == null ? 0 : Math.min(sec.getKeys(false).size(), MAX_ITEMS);

        // empty row on top, item rows in the middle (each row centered), empty row at the bottom
        int rows = Math.max(1, (itemCount + PER_ROW - 1) / PER_ROW);
        this.slots = new int[itemCount];
        for (int i = 0; i < itemCount; i++) {
            int row = i / PER_ROW;
            int inRow = Math.min(PER_ROW, itemCount - row * PER_ROW);
            int offset = (PER_ROW - inRow) / 2;
            slots[i] = (row + 1) * 9 + 1 + offset + (i % PER_ROW);
        }
        int bottom = (rows + 1) * 9;
        this.backSlot = bottom;
        this.infoSlot = bottom + 8;
        this.inventory = Bukkit.createInventory(this, (rows + 2) * 9, Component.text(title));
        build();
    }

    public int backSlot() {
        return backSlot;
    }

    public boolean isMain() {
        return category == null && !shardShop;
    }

    public boolean isShardShop() {
        return shardShop;
    }

    public String category() {
        return category;
    }

    public ConfigurationSection section() {
        if (shardShop) return plugin.shopConfig().getConfigurationSection("shardshop.items");
        return isMain()
                ? plugin.shopConfig().getConfigurationSection("categories")
                : plugin.shopConfig().getConfigurationSection("categories." + category + ".items");
    }

    /** Config key (category name or product name) sitting in this slot, or null. */
    public String keyAt(int slot) {
        ConfigurationSection section = section();
        if (section == null) return null;
        for (int i = 0; i < itemCount; i++) {
            if (slots[i] != slot) continue;
            List<String> keys = new ArrayList<>(section.getKeys(false));
            return i < keys.size() ? keys.get(i) : null;
        }
        return null;
    }

    private void build() {
        ConfigurationSection section = section();
        if (section != null) {
            int i = 0;
            for (String key : section.getKeys(false)) {
                if (i >= itemCount) break;
                ItemStack icon = isMain() ? categoryIcon(key) : productIcon(section, key);
                inventory.setItem(slots[i++], icon);
            }
        }

        ItemStack back = new ItemStack(Material.RED_STAINED_GLASS_PANE);
        ItemMeta bm = back.getItemMeta();
        bm.displayName(plain(isMain() || shardShop ? "<red>Close" : "<red>Back"));
        back.setItemMeta(bm);
        inventory.setItem(backSlot, back);
    }

    private ItemStack categoryIcon(String key) {
        String path = "categories." + key;
        Material mat = Material.matchMaterial(plugin.shopConfig().getString(path + ".icon", "CHEST"));
        if (mat == null) mat = Material.CHEST;
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plain(plugin.shopConfig().getString(path + ".name", key)));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack productIcon(ConfigurationSection items, String key) {
        ShopItem product = ShopItem.parse(items, key);
        if (product == null) {
            plugin.getLogger().warning("Invalid shop entry: " + items.getCurrentPath() + "." + key);
            ItemStack barrier = new ItemStack(Material.BARRIER);
            ItemMeta m = barrier.getItemMeta();
            m.displayName(plain("<red>Invalid entry: " + key));
            barrier.setItemMeta(m);
            return barrier;
        }

        Economy eco = plugin.economy();
        ItemStack item = product.create(1);
        ItemMeta meta = item.getItemMeta();
        if (product.givesShards()) {
            meta.displayName(MM.deserialize(product.displayName()).decoration(TextDecoration.ITALIC, false));
        }
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        if (!lore.isEmpty()) lore.add(Component.empty());
        if (product.givesShards()) lore.add(plain("<gray>Gives: <light_purple>" + eco.format(Economy.SHARDS, product.giveShards)));
        if (product.either()) {
            lore.add(plain("<gray>Left click: <green>" + eco.format(Economy.MONEY, product.money)));
            lore.add(plain("<gray>Right click: <light_purple>" + eco.format(Economy.SHARDS, product.shards)));
            lore.add(plain("<dark_gray>(pay with one of them)"));
        } else {
            if (product.money > 0) lore.add(plain("<gray>Price: <green>" + eco.format(Economy.MONEY, product.money)));
            if (product.shards > 0) lore.add(plain("<gray>Price: <light_purple>" + eco.format(Economy.SHARDS, product.shards)));
        }
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    public void open(Player player) {
        Economy eco = plugin.economy();
        ItemStack book = new ItemStack(Material.BOOK);
        ItemMeta km = book.getItemMeta();
        km.displayName(plain("<gold>Info"));
        List<Component> lore = new ArrayList<>();
        lore.add(plain("<gray>Money: <green>" + eco.format(Economy.MONEY, eco.get(player.getUniqueId(), Economy.MONEY))));
        lore.add(plain("<gray>Shards: <light_purple>" + eco.format(Economy.SHARDS, eco.get(player.getUniqueId(), Economy.SHARDS))));
        lore.add(Component.empty());
        if (shardShop) {
            lore.add(plain("<gray>Click an item to buy it with shards"));
        } else {
            lore.add(plain("<gray>Left click: <white>buy 1"));
            lore.add(plain("<gray>Right click: <white>buy 16"));
            lore.add(plain("<gray>Shift click: <white>buy 64"));
            lore.add(Component.empty());
            lore.add(plain("<gray>Spawners: <green>left = money<gray>, <light_purple>right = shards"));
        }
        km.lore(lore);
        book.setItemMeta(km);
        inventory.setItem(infoSlot, book);

        player.openInventory(inventory);
    }

    private static Component plain(String mini) {
        return MM.deserialize(mini).decoration(TextDecoration.ITALIC, false);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
