package me.shop;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Menu sounds. Configured in config.yml under "sounds:" as "sound.key,volume,pitch".
 * Plays a click sound on every button of the plugin's menus; buy / cancel / error replace the click.
 */
public class Sounds implements Listener {

    private final ShopPlugin plugin;
    /** tick in which a special sound (buy/cancel/error) was last played for a player, so the click doesn't stack on it */
    private final Map<UUID, Integer> special = new HashMap<>();

    public Sounds(ShopPlugin plugin) {
        this.plugin = plugin;
    }

    /** name = click, buy, cancel, error (any key under "sounds:" in config.yml). */
    public void play(Player player, String name) {
        if (!plugin.getConfig().getBoolean("sounds.enabled", true)) return;
        String raw = plugin.getConfig().getString("sounds." + name);
        if (raw == null || raw.isBlank()) return;
        if (!name.equals("click")) special.put(player.getUniqueId(), Bukkit.getCurrentTick());

        String[] parts = raw.split(",");
        try {
            float volume = parts.length > 1 ? Float.parseFloat(parts[1].trim()) : 1f;
            float pitch = parts.length > 2 ? Float.parseFloat(parts[2].trim()) : 1f;
            player.playSound(Sound.sound(Key.key(parts[0].trim().toLowerCase()), Sound.Source.MASTER, volume, pitch));
        } catch (RuntimeException ex) {   // bad key or number in config.yml
            plugin.getLogger().warning("Invalid sound in config.yml (sounds." + name + "): " + raw);
        }
    }

    private static boolean isOurMenu(Object holder) {
        return holder instanceof ShopMenu || holder instanceof AuctionMenu || holder instanceof TeamMenu
                || holder instanceof OrdersMenu || holder instanceof OrderCreateMenu;
    }

    /** Runs after the menus' own handlers (MONITOR), so a buy/cancel sound has already been played if there is one. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(InventoryClickEvent e) {
        if (!isOurMenu(e.getInventory().getHolder())) return;
        if (e.getClickedInventory() != e.getInventory()) return;
        if (!(e.getWhoClicked() instanceof Player player)) return;
        ItemStack clicked = e.getCurrentItem();
        if (clicked == null || clicked.getType().isAir()) return;
        Integer last = special.get(player.getUniqueId());
        if (last != null && last == Bukkit.getCurrentTick()) return;
        play(player, "click");
    }
}
