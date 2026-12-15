package me.shop;

import me.shop.OrderBook.Order;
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

import java.util.ArrayList;
import java.util.List;

/** /orders: browse everybody's buy orders (BROWSE) or manage your own (MINE). */
public class OrdersMenu implements InventoryHolder {

    public enum Mode { BROWSE, MINE }

    public static final int PER_PAGE = 45;
    public static final int PREV_SLOT = 45;
    public static final int TOGGLE_SLOT = 46;
    public static final int NEW_SLOT = 47;
    public static final int INFO_SLOT = 49;
    public static final int CLOSE_SLOT = 52;
    public static final int NEXT_SLOT = 53;

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final ShopPlugin plugin;
    private final Player viewer;
    private final Mode mode;
    private final int page;
    private final int pages;
    private final List<Order> shown;
    private final Inventory inventory;

    public OrdersMenu(ShopPlugin plugin, Player viewer, Mode mode, int page) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.mode = mode;

        List<Order> all = mode == Mode.BROWSE
                ? plugin.orders().open()
                : plugin.orders().byPlayer(viewer.getUniqueId());

        this.pages = Math.max(1, (int) Math.ceil(all.size() / (double) PER_PAGE));
        this.page = Math.max(0, Math.min(page, pages - 1));
        int from = this.page * PER_PAGE;
        this.shown = new ArrayList<>(all.subList(from, Math.min(all.size(), from + PER_PAGE)));

        String title = (mode == Mode.BROWSE ? "Orders" : "Your orders") + " (" + (this.page + 1) + "/" + pages + ")";
        this.inventory = Bukkit.createInventory(this, 54, Component.text(title));
        build();
    }

    public Mode mode() { return mode; }
    public int page() { return page; }
    public int pages() { return pages; }

    public Order orderAt(int slot) {
        return slot >= 0 && slot < shown.size() ? shown.get(slot) : null;
    }

    private void build() {
        Economy eco = plugin.economy();
        for (int i = 0; i < shown.size(); i++) inventory.setItem(i, icon(shown.get(i)));

        if (page > 0) inventory.setItem(PREV_SLOT, named(Material.ARROW, "<yellow>Previous page"));
        if (page < pages - 1) inventory.setItem(NEXT_SLOT, named(Material.ARROW, "<yellow>Next page"));
        inventory.setItem(CLOSE_SLOT, named(Material.RED_STAINED_GLASS_PANE, "<red>Close"));
        inventory.setItem(TOGGLE_SLOT, named(mode == Mode.BROWSE ? Material.CHEST : Material.ENDER_CHEST,
                mode == Mode.BROWSE ? "<gold>Your orders" : "<gold>Browse orders"));

        ItemStack create = named(Material.LIME_STAINED_GLASS_PANE, "<green>New order");
        ItemMeta cm = create.getItemMeta();
        cm.lore(List.of(plain("<gray>Hold the item you want to buy and click,"),
                plain("<gray>or use <white>/orders create <item>")));
        create.setItemMeta(cm);
        inventory.setItem(NEW_SLOT, create);

        ItemStack book = new ItemStack(Material.BOOK);
        ItemMeta m = book.getItemMeta();
        m.displayName(plain("<gold>Info"));
        List<Component> lore = new ArrayList<>();
        lore.add(plain("<gray>Money: <green>" + eco.format(Economy.MONEY, eco.get(viewer.getUniqueId(), Economy.MONEY))));
        lore.add(Component.empty());
        if (mode == Mode.BROWSE) {
            lore.add(plain("<gray>Click an order to sell it"));
            lore.add(plain("<gray>the items from your inventory."));
        } else {
            lore.add(plain("<gray>Left click: <white>claim delivered items"));
            lore.add(plain("<gray>Right click: <white>cancel + refund"));
        }
        m.lore(lore);
        book.setItemMeta(m);
        inventory.setItem(INFO_SLOT, book);
    }

    private ItemStack icon(Order o) {
        Economy eco = plugin.economy();
        ItemStack icon = new ItemStack(o.material, Math.max(1, Math.min(o.remaining, o.material.getMaxStackSize())));
        ItemMeta meta = icon.getItemMeta();
        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        lore.add(plain("<gray>Buyer: <white>" + o.ownerName));
        lore.add(plain("<gray>Pays: <green>" + eco.format(o.price) + "<gray> each"));
        lore.add(plain("<gray>Wants: <white>" + o.remaining + "<gray> / " + o.total));
        lore.add(plain("<gray>Total left: <green>" + eco.format(o.price * o.remaining)));
        if (mode == Mode.MINE) {
            lore.add(plain("<gray>Delivered: <aqua>" + o.stored));
            lore.add(Component.empty());
            if (o.stored > 0) lore.add(plain("<yellow>Left click: claim " + o.stored + " item(s)"));
            if (o.remaining > 0) lore.add(plain("<yellow>Right click: cancel and refund"));
        } else {
            lore.add(Component.empty());
            lore.add(plain(o.owner.equals(viewer.getUniqueId()) ? "<red>This is your order" : "<yellow>Click to sell"));
        }
        meta.lore(lore);
        icon.setItemMeta(meta);
        return icon;
    }

    private ItemStack named(Material mat, String mini) {
        ItemStack item = new ItemStack(mat);
        ItemMeta m = item.getItemMeta();
        m.displayName(plain(mini));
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
