package me.shop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Teams: storage (teams.yml), invites, team chat toggle and lookups. */
public class TeamManager {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    public static class Team {
        public final String name;
        public UUID owner;
        public boolean pvp = false; // friendly fire off by default
        public final Set<UUID> members = new LinkedHashSet<>();

        public Team(String name, UUID owner) {
            this.name = name;
            this.owner = owner;
            this.members.add(owner);
        }
    }

    public record Invite(String team, UUID inviter, long expires) {}

    private final ShopPlugin plugin;
    private final File file;
    private final Map<String, Team> teams = new LinkedHashMap<>();   // key = lowercase name
    private final Map<UUID, String> byPlayer = new HashMap<>();       // player -> team key
    private final Map<UUID, Invite> invites = new HashMap<>();
    private final Set<UUID> chatOn = new HashSet<>();

    public TeamManager(ShopPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "teams.yml");
        load();
    }

    public static boolean validName(String name) {
        return name != null && name.matches("[A-Za-z0-9_]{3,12}");
    }

    public int maxSize() {
        return Math.max(2, plugin.getConfig().getInt("team.max-size", 10));
    }

    // ---------- lookups ----------

    public Team get(String name) {
        return name == null ? null : teams.get(name.toLowerCase());
    }

    public Team teamOf(UUID player) {
        String key = byPlayer.get(player);
        return key == null ? null : teams.get(key);
    }

    public boolean sameTeam(UUID a, UUID b) {
        Team ta = teamOf(a);
        return ta != null && ta == teamOf(b);
    }

    public Collection<Team> all() {
        return teams.values();
    }

    public static String nameOf(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n == null ? id.toString().substring(0, 8) : n;
    }

    // ---------- changes ----------

    public Team create(String name, UUID owner) {
        Team t = new Team(name, owner);
        teams.put(name.toLowerCase(), t);
        byPlayer.put(owner, name.toLowerCase());
        save();
        return t;
    }

    public void addMember(Team t, UUID id) {
        t.members.add(id);
        byPlayer.put(id, t.name.toLowerCase());
        invites.remove(id);
        save();
    }

    /** Removes a player from his team. The owner leaving passes the team on, or disbands it if he was alone. */
    public void removeMember(Team t, UUID id) {
        t.members.remove(id);
        byPlayer.remove(id);
        chatOn.remove(id);
        if (t.members.isEmpty()) {
            teams.remove(t.name.toLowerCase());
        } else if (t.owner.equals(id)) {
            t.owner = t.members.iterator().next();
        }
        save();
    }

    public void disband(Team t) {
        for (UUID id : t.members) {
            byPlayer.remove(id);
            chatOn.remove(id);
        }
        teams.remove(t.name.toLowerCase());
        save();
    }

    public void setPvp(Team t, boolean pvp) {
        t.pvp = pvp;
        save();
    }

    // ---------- invites ----------

    public void invite(UUID target, Invite invite) {
        invites.put(target, invite);
    }

    /** The pending invite for a player, or null if none / expired. */
    public Invite pendingInvite(UUID target) {
        Invite inv = invites.get(target);
        if (inv == null) return null;
        if (inv.expires() < System.currentTimeMillis()) {
            invites.remove(target);
            return null;
        }
        return inv;
    }

    public void clearInvite(UUID target) {
        invites.remove(target);
    }

    // ---------- chat ----------

    public boolean isChatOn(UUID id) {
        return chatOn.contains(id);
    }

    public boolean toggleChat(UUID id) {
        if (!chatOn.remove(id)) {
            chatOn.add(id);
            return true;
        }
        return false;
    }

    public void setChat(UUID id, boolean on) {
        if (on) chatOn.add(id);
        else chatOn.remove(id);
    }

    /** Sends a team chat message from a player to every online member. */
    public void chat(Player from, Component message) {
        Team t = teamOf(from.getUniqueId());
        if (t == null) return;
        Component line = MM.deserialize("<dark_aqua>[Team] <aqua>" + from.getName() + "<gray>: ")
                .append(message.colorIfAbsent(NamedTextColor.WHITE));
        for (UUID id : t.members) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(line);
        }
        Bukkit.getConsoleSender().sendMessage(line);
    }

    public void broadcast(Team t, String mini) {
        Component line = MM.deserialize(mini);
        for (UUID id : t.members) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(line);
        }
    }

    // ---------- storage ----------

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = y.getConfigurationSection("teams");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(key);
            if (s == null) continue;
            UUID owner;
            try {
                owner = UUID.fromString(s.getString("owner", ""));
            } catch (IllegalArgumentException e) {
                continue;
            }
            Team t = new Team(s.getString("name", key), owner);
            t.pvp = s.getBoolean("pvp", false);
            for (String m : s.getStringList("members")) {
                try {
                    t.members.add(UUID.fromString(m));
                } catch (IllegalArgumentException ignored) {
                }
            }
            teams.put(t.name.toLowerCase(), t);
            for (UUID id : t.members) byPlayer.put(id, t.name.toLowerCase());
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Team t : teams.values()) {
            String base = "teams." + t.name.toLowerCase();
            y.set(base + ".name", t.name);
            y.set(base + ".owner", t.owner.toString());
            y.set(base + ".pvp", t.pvp);
            List<String> members = new ArrayList<>();
            for (UUID id : t.members) members.add(id.toString());
            y.set(base + ".members", members);
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save teams.yml: " + e.getMessage());
        }
    }
}
