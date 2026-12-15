package me.shop;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Timed items (Crystal Axe / Pickaxe, "duration-hours" in shop.yml) vanish once their time is over. */
public class ExpiryManager implements Listener {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final ShopPlugin plugin;

    public ExpiryManager(ShopPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) scan(p);
        }, 200L, 200L);
    }

    public static boolean expired(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        Long at = item.getItemMeta().getPersistentDataContainer().get(ShopItem.EXPIRES, PersistentDataType.LONG);
        return at != null && at <= System.currentTimeMillis();
    }

    private void scan(Player p) {
        scan(p, p.getInventory());
        scan(p, p.getEnderChest());
    }

    private void scan(Player p, Inventory inv) {
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (expired(item)) {
                inv.setItem(i, null);
                notice(p, item);
            }
        }
    }

    private void notice(Player p, ItemStack item) {
        String name = item.getItemMeta().hasDisplayName()
                ? MM.serialize(item.getItemMeta().displayName()) : item.getType().name();
        p.sendMessage(MM.deserialize("<red>Your <white>" + MM.stripTags(name) + "<red> has expired."));
        plugin.sounds().play(p, "cancel");
    }

    /** Stops an expired tool the moment it is used (before the next scan). */
    private boolean blockIfExpired(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!expired(hand)) return false;
        p.getInventory().setItemInMainHand(null);
        notice(p, hand);
        return true;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        scan(e.getPlayer());
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (blockIfExpired(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (blockIfExpired(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onHit(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player p && blockIfExpired(p)) e.setCancelled(true);
    }
}
