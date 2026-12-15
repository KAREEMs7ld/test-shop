package me.shop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/**
 * The "Buying <item>" screen (27 slots):
 * <pre>
 *  row 2:  [price +100][+10][+1]  .  .  [ITEM]  .  [amount +1][+10][+16]
 *  row 3:  .  .  .  [CANCEL]  .  [BUY]  .  .  .
 * </pre>
 * Left click on a green/yellow pane adds, right click subtracts.
 */
public class OrderCreateMenu implements InventoryHolder {

    public static final int ITEM_SLOT = 13;
    public static final int[] AMOUNT_SLOTS = {15, 16, 17};
    public static final int[] AMOUNT_STEPS = {1, 10, 16};
    public static final int[] PRICE_SLOTS = {11, 10, 9};
    public static final int[] PRICE_STEPS = {1, 10, 100};
    public static final int CANCEL_SLOT = 21;
    public static final int BUY_SLOT = 23;

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final ShopPlugin plugin;
    private final Player viewer;
    private final Material material;
    private final Inventory inventory;
    private int amount = 1;
    private double price;

    public OrderCreateMenu(ShopPlugin plugin, Player viewer, Material material) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.material = material;
        this.price = Math.max(1, Math.round(plugin.sellPrices().price(material)));
        this.inventory = Bukkit.createInventory(this, 27, Component.text("Buying " + ShopItem.pretty(material.name())));
        build();
    }

    public Material material() { return material; }
    public int amount() { return amount; }
    public double price() { return price; }
    public double total() { return price * amount; }

    public int maxAmount() {
        return Math.max(1, plugin.getConfig().getInt("orders.max-amount", 2304));
    }

    public double maxPrice() {
        return Math.max(1, plugin.getConfig().getDouble("orders.max-price", 1_000_000));
    }

    /** @param sign +1 on left click, -1 on right click */
    public void changeAmount(int step, int sign) {
        amount = Math.max(1, Math.min(maxAmount(), amount + sign * step));
        build();
    }

    public void changePrice(int step, int sign) {
        price = Math.max(1, Math.min(maxPrice(), price + sign * step));
        build();
    }

    private void build() {
        Economy eco = plugin.economy();

        ItemStack item = new ItemStack(material, Math.min(amount, material.getMaxStackSize()));
        ItemMeta im = item.getItemMeta();
        im.displayName(plain("<white>" + ShopItem.pretty(material.name())));
        im.lore(List.of(
                Component.empty(),
                plain("<gray>Amount: <white>" + amount),
                plain("<gray>Price each: <green>" + eco.format(price)),
                plain("<gray>Total: <green>" + eco.format(total())),
                plain("<gray>Your money: <green>" + eco.format(Economy.MONEY, eco.get(viewer.getUniqueId(), Economy.MONEY)))));
        item.setItemMeta(im);
        inventory.setItem(ITEM_SLOT, item);

        for (int i = 0; i < AMOUNT_SLOTS.length; i++) {
            ItemStack p = pane(Material.LIME_STAINED_GLASS_PANE, AMOUNT_STEPS[i], "<green>Amount: +" + AMOUNT_STEPS[i],
                    "<gray>Left click: <white>+" + AMOUNT_STEPS[i], "<gray>Right click: <white>-" + AMOUNT_STEPS[i]);
            inventory.setItem(AMOUNT_SLOTS[i], p);
        }
        for (int i = 0; i < PRICE_SLOTS.length; i++) {
            ItemStack p = pane(Material.YELLOW_STAINED_GLASS_PANE, 1, "<gold>Price each: +" + PRICE_STEPS[i],
                    "<gray>Left click: <white>+" + PRICE_STEPS[i], "<gray>Right click: <white>-" + PRICE_STEPS[i]);
            inventory.setItem(PRICE_SLOTS[i], p);
        }
        inventory.setItem(CANCEL_SLOT, pane(Material.RED_STAINED_GLASS_PANE, 1, "<red>Cancel"));
        inventory.setItem(BUY_SLOT, pane(Material.LIME_STAINED_GLASS_PANE, 1, "<green>Buy",
                "<gray>Order: <white>" + amount + "x " + ShopItem.pretty(material.name()),
                "<gray>Cost now: <green>" + eco.format(total())));
    }

    private ItemStack pane(Material mat, int count, String name, String... lore) {
        ItemStack item = new ItemStack(mat, count);
        ItemMeta m = item.getItemMeta();
        m.displayName(plain(name));
        if (lore.length > 0) m.lore(java.util.Arrays.stream(lore).map(OrderCreateMenu::plain).toList());
        item.setItemMeta(m);
        return item;
    }

    private static Component plain(String mini) {
        return MM.deserialize(mini).decoration(TextDecoration.ITALIC, false);
    }

    public void open() {
        viewer.openInventory(inventory);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
