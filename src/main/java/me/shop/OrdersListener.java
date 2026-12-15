package me.shop;

import me.shop.OrderBook.Order;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.Map;
import java.util.UUID;

public class OrdersListener implements Listener {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final ShopPlugin plugin;

    public OrdersListener(ShopPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        var holder = e.getInventory().getHolder();
        if (holder instanceof OrdersMenu || holder instanceof OrderCreateMenu) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        var holder = e.getInventory().getHolder();
        if (!(holder instanceof OrdersMenu) && !(holder instanceof OrderCreateMenu)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getInventory()) return;
        if (!(e.getWhoClicked() instanceof Player player)) return;

        if (holder instanceof OrderCreateMenu menu) createClick(player, menu, e);
        else if (holder instanceof OrdersMenu menu) listClick(player, menu, e);
    }

    // ---------------------------------------------------------------- "Buying <item>" screen

    private void createClick(Player player, OrderCreateMenu menu, InventoryClickEvent e) {
        int slot = e.getSlot();
        int sign = e.isRightClick() ? -1 : 1;

        if (slot == OrderCreateMenu.CANCEL_SLOT) {
            plugin.sounds().play(player, "cancel");
            player.closeInventory();
            msg(player, "<red>Order cancelled.");
            return;
        }
        if (slot == OrderCreateMenu.BUY_SLOT) {
            confirm(player, menu);
            return;
        }
        for (int i = 0; i < OrderCreateMenu.AMOUNT_SLOTS.length; i++) {
            if (slot == OrderCreateMenu.AMOUNT_SLOTS[i]) menu.changeAmount(OrderCreateMenu.AMOUNT_STEPS[i], sign);
        }
        for (int i = 0; i < OrderCreateMenu.PRICE_SLOTS.length; i++) {
            if (slot == OrderCreateMenu.PRICE_SLOTS[i]) menu.changePrice(OrderCreateMenu.PRICE_STEPS[i], sign);
        }
    }

    private void confirm(Player player, OrderCreateMenu menu) {
        Economy eco = plugin.economy();
        UUID id = player.getUniqueId();
        int max = plugin.getConfig().getInt("orders.max-per-player", 10);
        if (plugin.orders().countBy(id) >= max) {
            msg(player, "<red>You already have " + max + " orders. Cancel or claim one first.");
            plugin.sounds().play(player, "error");
            return;
        }
        double total = menu.total();
        if (!eco.withdraw(id, Economy.MONEY, total)) {
            msg(player, "<red>You need <white>" + eco.format(total) + "<red> for this order.");
            plugin.sounds().play(player, "error");
            return;
        }
        plugin.orders().add(new Order(UUID.randomUUID().toString(), id, player.getName(), menu.material(),
                menu.price(), menu.amount(), menu.amount(), 0, System.currentTimeMillis()));
        plugin.sounds().play(player, "buy");
        player.closeInventory();
        msg(player, "<green>Order placed: <white>" + menu.amount() + "x " + ShopItem.pretty(menu.material().name())
                + "<green> at <white>" + eco.format(menu.price()) + "<green> each. <gray>(" + eco.format(total) + " reserved)");
    }

    // ---------------------------------------------------------------- /orders list

    private void listClick(Player player, OrdersMenu menu, InventoryClickEvent e) {
        int slot = e.getSlot();
        switch (slot) {
            case OrdersMenu.CLOSE_SLOT -> { plugin.sounds().play(player, "cancel"); player.closeInventory(); return; }
            case OrdersMenu.PREV_SLOT -> {
                if (menu.page() > 0) new OrdersMenu(plugin, player, menu.mode(), menu.page() - 1).open();
                return;
            }
            case OrdersMenu.NEXT_SLOT -> {
                if (menu.page() < menu.pages() - 1) new OrdersMenu(plugin, player, menu.mode(), menu.page() + 1).open();
                return;
            }
            case OrdersMenu.TOGGLE_SLOT -> {
                OrdersMenu.Mode other = menu.mode() == OrdersMenu.Mode.BROWSE ? OrdersMenu.Mode.MINE : OrdersMenu.Mode.BROWSE;
                new OrdersMenu(plugin, player, other, 0).open();
                return;
            }
            case OrdersMenu.NEW_SLOT -> {
                Material held = player.getInventory().getItemInMainHand().getType();
                if (held.isAir()) {
                    msg(player, "<gray>Hold the item you want to buy, or use <white>/orders create <item>");
                    plugin.sounds().play(player, "error");
                } else {
                    new OrderCreateMenu(plugin, player, held).open();
                }
                return;
            }
            default -> { }
        }

        Order o = menu.orderAt(slot);
        if (o == null) return;
        if (plugin.orders().get(o.id) == null) {
            msg(player, "<red>That order is no longer available.");
            plugin.sounds().play(player, "error");
        } else if (menu.mode() == OrdersMenu.Mode.BROWSE) {
            fill(player, o);
        } else if (e.isRightClick()) {
            cancel(player, o);
        } else {
            claim(player, o);
        }
        new OrdersMenu(plugin, player, menu.mode(), menu.page()).open();
    }

    /** A seller hands the items of their inventory to the order and is paid from the buyer's reserved money. */
    private void fill(Player player, Order o) {
        Economy eco = plugin.economy();
        if (o.owner.equals(player.getUniqueId())) {
            msg(player, "<red>You can't fill your own order.");
            plugin.sounds().play(player, "error");
            return;
        }
        if (o.remaining <= 0) {
            msg(player, "<red>That order is already full.");
            plugin.sounds().play(player, "error");
            return;
        }
        int n = take(player, o.material, o.remaining);
        if (n <= 0) {
            msg(player, "<red>You don't have any plain <white>" + ShopItem.pretty(o.material.name()) + "<red> to sell.");
            plugin.sounds().play(player, "error");
            return;
        }
        double pay = o.price * n;
        eco.add(player.getUniqueId(), Economy.MONEY, pay);
        o.remaining -= n;
        o.stored += n;
        plugin.orders().save();
        plugin.sounds().play(player, "buy");
        msg(player, "<green>Sold <white>" + n + "x " + ShopItem.pretty(o.material.name()) + "<green> for <white>" + eco.format(pay));

        Player owner = Bukkit.getPlayer(o.owner);
        if (owner != null) {
            msg(owner, "<green>" + player.getName() + " delivered <white>" + n + "x "
                    + ShopItem.pretty(o.material.name()) + "<green> to your order. Use <white>/orders<green> to claim.");
            plugin.sounds().play(owner, "buy");
        }
    }

    private void claim(Player player, Order o) {
        if (o.stored <= 0) {
            msg(player, "<gray>Nothing to claim yet.");
            plugin.sounds().play(player, "error");
            return;
        }
        int amount = o.stored;
        o.stored = 0;
        giveItems(player, o.material, amount);
        plugin.orders().cleanup(o);
        plugin.sounds().play(player, "buy");
        msg(player, "<green>Claimed <white>" + amount + "x " + ShopItem.pretty(o.material.name()));
    }

    private void cancel(Player player, Order o) {
        if (o.remaining <= 0) {
            msg(player, "<gray>This order is already complete.");
            plugin.sounds().play(player, "error");
            return;
        }
        Economy eco = plugin.economy();
        double refund = o.price * o.remaining;
        o.remaining = 0;
        eco.add(player.getUniqueId(), Economy.MONEY, refund);
        plugin.orders().cleanup(o);
        plugin.sounds().play(player, "cancel");
        msg(player, "<yellow>Order cancelled. Refunded <white>" + eco.format(refund)
                + (o.stored > 0 ? "<yellow>. Claim the delivered items from your orders." : ""));
    }

    // ---------------------------------------------------------------- inventory helpers

    private static boolean plainStack(ItemStack s, Material m) {
        return s != null && s.getType() == m && !s.hasItemMeta();
    }

    /** Removes up to 'max' plain items of this type from the main inventory, returns how many were taken. */
    private int take(Player player, Material m, int max) {
        PlayerInventory inv = player.getInventory();
        ItemStack[] contents = inv.getStorageContents();
        int taken = 0;
        for (int i = 0; i < contents.length && taken < max; i++) {
            ItemStack s = contents[i];
            if (!plainStack(s, m)) continue;
            int n = Math.min(s.getAmount(), max - taken);
            taken += n;
            if (n >= s.getAmount()) inv.setItem(i, null);
            else {
                s.setAmount(s.getAmount() - n);
                inv.setItem(i, s);
            }
        }
        return taken;
    }

    private void giveItems(Player player, Material m, int amount) {
        int stack = m.getMaxStackSize();
        int left = amount;
        while (left > 0) {
            int n = Math.min(left, stack);
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(new ItemStack(m, n));
            overflow.values().forEach(i -> player.getWorld().dropItem(player.getLocation(), i));
            left -= n;
        }
    }

    private void msg(Player to, String mini) {
        to.sendMessage(MM.deserialize(mini));
    }
}
