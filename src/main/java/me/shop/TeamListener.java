package me.shop;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Friendly fire protection (/team pvp) and team chat. */
public class TeamListener implements Listener {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final ShopPlugin plugin;

    public TeamListener(ShopPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;

        Player attacker = null;
        if (e.getDamager() instanceof Player direct) {
            attacker = direct;
        } else if (e.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
            attacker = shooter;
        }
        if (attacker == null || attacker.equals(victim)) return;

        TeamManager teams = plugin.teams();
        TeamManager.Team team = teams.teamOf(attacker.getUniqueId());
        if (team == null || team != teams.teamOf(victim.getUniqueId())) return;

        if (!team.pvp) {
            e.setCancelled(true);
            attacker.sendActionBar(MM.deserialize("<red>You can't hurt your teammate <gray>(/team pvp enable)"));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        TeamManager teams = plugin.teams();
        if (!teams.isChatOn(p.getUniqueId())) return;
        if (teams.teamOf(p.getUniqueId()) == null) {
            teams.setChat(p.getUniqueId(), false);
            return;
        }
        e.setCancelled(true);
        teams.chat(p, e.message());
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof TeamMenu menu)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getInventory()) return;
        if (e.getWhoClicked() instanceof Player p) menu.click(p, e.getRawSlot(), e.getClick());
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof TeamMenu) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.teams().setChat(e.getPlayer().getUniqueId(), false);
    }
}
