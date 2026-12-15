package me.shop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** /team gui ("Team Manager"). Every button just runs the matching /team command. */
public class TeamMenu implements InventoryHolder {

    public enum Mode { MAIN, INVITE, MEMBERS, TEAMS }

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final ShopPlugin plugin;
    private final Player viewer;
    private final TeamManager teams;
    private final Inventory inventory;
    private final Map<Integer, Consumer<ClickType>> actions = new HashMap<>();

    public TeamMenu(ShopPlugin plugin, Player viewer, Mode mode) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.teams = plugin.teams();

        String title = switch (mode) {
            case MAIN -> "<aqua><bold>Team Manager";
            case INVITE -> "<aqua><bold>Invite Player";
            case MEMBERS -> "<aqua><bold>Team Members";
            case TEAMS -> "<aqua><bold>All Teams";
        };
        this.inventory = Bukkit.createInventory(this, 54, MM.deserialize(title));

        TeamManager.Team team = teams.teamOf(viewer.getUniqueId());
        switch (mode) {
            case MAIN -> { if (team == null) buildNoTeam(); else buildTeam(team); }
            case INVITE -> buildInvite(team);
            case MEMBERS -> buildMembers(team);
            case TEAMS -> buildTeams();
        }
    }

    public void open() {
        viewer.openInventory(inventory);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void click(Player p, int slot, ClickType click) {
        Consumer<ClickType> action = actions.get(slot);
        if (action != null) action.accept(click);
    }

    // ---------- main menu ----------

    private void buildTeam(TeamManager.Team team) {
        boolean owner = team.owner.equals(viewer.getUniqueId());
        boolean chat = teams.isChatOn(viewer.getUniqueId());

        set(13, Material.LIGHT_BLUE_BANNER, "<aqua><bold>" + team.name.toUpperCase(),
                List.of("<gray>Members: <white>" + team.members.size() + "/" + teams.maxSize(),
                        "<gray>Owner: <white>" + TeamManager.nameOf(team.owner),
                        "<gray>Team PvP: " + flag(team.pvp)),
                null);

        set(20, Material.COMPASS, "<aqua><bold>TEAMS",
                List.of("<gray>Browse every team", "", left("open the list")),
                c -> reopen(Mode.TEAMS));

        set(21, Material.ENDER_PEARL, "<aqua><bold>INVITE",
                owner ? List.of("<gray>Invite an online player", "", left("pick a player"))
                        : List.of("<gray>Invite an online player", "", "<dark_gray>Only the owner can invite"),
                c -> { if (owner) reopen(Mode.INVITE); });

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta sm = (SkullMeta) head.getItemMeta();
        sm.setOwningPlayer(viewer);
        sm.displayName(plain("<aqua><bold>MEMBERS"));
        sm.lore(List.of(plain("<gray>See who is in your team"), plain(""), plain(left("open the list"))));
        head.setItemMeta(sm);
        inventory.setItem(22, head);
        actions.put(22, c -> reopen(Mode.MEMBERS));

        set(23, Material.DIAMOND_SWORD, "<aqua><bold>TEAM PvP",
                owner ? List.of("<gray>enabled: " + flag(team.pvp), "", left("enable/disable team PvP"))
                        : List.of("<gray>enabled: " + flag(team.pvp), "", "<dark_gray>Only the owner can change this"),
                c -> { if (owner && c.isLeftClick()) run("team pvp " + (team.pvp ? "disable" : "enable"), Mode.MAIN); });

        set(24, Material.WRITABLE_BOOK, "<aqua><bold>TEAM CHAT",
                List.of("<gray>enabled: " + flag(chat), "", left("toggle team chat"), "<dark_gray>Or use /tc <message>"),
                c -> { if (c.isLeftClick()) run("team chat", Mode.MAIN); });

        set(31, Material.NETHERITE_SWORD, "<red><bold>DISBAND",
                owner ? List.of("<gray>Deletes the team for everyone", "", "<dark_red><bold>SHIFT + CLICK</bold> <gray>to disband")
                        : List.of("<gray>Deletes the team for everyone", "", "<dark_gray>Only the owner can disband"),
                c -> {
                    if (owner && c.isShiftClick()) {
                        viewer.performCommand("team disband");
                        viewer.closeInventory();
                    }
                });

        set(40, Material.OAK_DOOR, "<red><bold>LEAVE",
                List.of("<gray>Leave your team", "", left("leave")),
                c -> {
                    if (c.isLeftClick()) {
                        viewer.performCommand("team leave");
                        viewer.closeInventory();
                    }
                });

        closeButton();
    }

    private void buildNoTeam() {
        set(13, Material.LIGHT_BLUE_BANNER, "<aqua><bold>NO TEAM", List.of("<gray>You are not in a team"), null);

        set(20, Material.COMPASS, "<aqua><bold>TEAMS",
                List.of("<gray>Browse every team", "", left("open the list")),
                c -> reopen(Mode.TEAMS));

        set(22, Material.BOOK, "<aqua><bold>CREATE",
                List.of("<gray>Type <white>/team create <name>", "<dark_gray>(3-12 letters, numbers or _)", "", left("get the command")),
                c -> {
                    viewer.closeInventory();
                    viewer.sendMessage(MM.deserialize("<aqua>Type <white>/team create <name> <aqua>to create your team."));
                });

        TeamManager.Invite inv = teams.pendingInvite(viewer.getUniqueId());
        if (inv == null) {
            set(23, Material.GRAY_STAINED_GLASS_PANE, "<gray>No pending invites", List.of(), null);
        } else {
            set(23, Material.EMERALD, "<green><bold>ACCEPT",
                    List.of("<gray>Team: <white>" + inv.team(), "<gray>From: <white>" + TeamManager.nameOf(inv.inviter()),
                            "", left("accept")),
                    c -> run("team accept", Mode.MAIN));
            set(24, Material.RED_STAINED_GLASS_PANE, "<red><bold>DECLINE",
                    List.of("<gray>Decline the invite", "", left("decline")),
                    c -> run("team deny", Mode.MAIN));
        }
        closeButton();
    }

    // ---------- sub menus ----------

    private void buildMembers(TeamManager.Team team) {
        if (team == null) { backButton(); return; }
        boolean owner = team.owner.equals(viewer.getUniqueId());
        int i = 0;
        for (UUID id : team.members) {
            if (i >= 45) break;
            OfflinePlayer op = Bukkit.getOfflinePlayer(id);
            String name = TeamManager.nameOf(id);
            boolean online = Bukkit.getPlayer(id) != null;
            boolean kickable = owner && !id.equals(viewer.getUniqueId());

            List<String> lore = new ArrayList<>();
            lore.add(id.equals(team.owner) ? "<yellow>Owner" : "<gray>Member");
            lore.add(online ? "<green>Online" : "<red>Offline");
            if (kickable) {
                lore.add("");
                lore.add("<dark_red><bold>SHIFT + CLICK</bold> <gray>to kick");
            }

            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta sm = (SkullMeta) head.getItemMeta();
            sm.setOwningPlayer(op);
            sm.displayName(plain("<aqua><bold>" + name));
            sm.lore(lore.stream().map(TeamMenu::plain).toList());
            head.setItemMeta(sm);
            inventory.setItem(i, head);
            if (kickable) {
                actions.put(i, c -> { if (c.isShiftClick()) run("team kick " + name, Mode.MEMBERS); });
            }
            i++;
        }
        backButton();
    }

    private void buildInvite(TeamManager.Team team) {
        int i = 0;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (i >= 45) break;
            if (o.equals(viewer) || teams.teamOf(o.getUniqueId()) != null) continue;
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta sm = (SkullMeta) head.getItemMeta();
            sm.setOwningPlayer(o);
            sm.displayName(plain("<aqua><bold>" + o.getName()));
            sm.lore(List.of(plain(left("invite"))));
            head.setItemMeta(sm);
            inventory.setItem(i, head);
            String name = o.getName();
            actions.put(i, c -> { if (c.isLeftClick()) run("team invite " + name, Mode.MAIN); });
            i++;
        }
        if (i == 0) {
            set(22, Material.GRAY_STAINED_GLASS_PANE, "<gray>No players to invite",
                    List.of("<dark_gray>Everyone online is already in a team"), null);
        }
        backButton();
    }

    private void buildTeams() {
        int i = 0;
        for (TeamManager.Team t : teams.all()) {
            if (i >= 45) break;
            set(i++, Material.LIGHT_BLUE_BANNER, "<aqua><bold>" + t.name.toUpperCase(),
                    List.of("<gray>Members: <white>" + t.members.size() + "/" + teams.maxSize(),
                            "<gray>Owner: <white>" + TeamManager.nameOf(t.owner),
                            "<gray>Team PvP: " + flag(t.pvp)),
                    null);
        }
        if (i == 0) set(22, Material.GRAY_STAINED_GLASS_PANE, "<gray>There are no teams yet", List.of(), null);
        backButton();
    }

    // ---------- helpers ----------

    private void closeButton() {
        set(49, Material.BARRIER, "<red><bold>CLOSE", List.of(), c -> viewer.closeInventory());
    }

    private void backButton() {
        set(49, Material.ARROW, "<yellow><bold>BACK", List.of(), c -> reopen(Mode.MAIN));
    }

    private static String flag(boolean on) {
        return on ? "<green><bold>TRUE" : "<red><bold>FALSE";
    }

    private static String left(String what) {
        return "<dark_gray><bold>LEFT CLICK</bold> <gray>to " + what;
    }

    /** Runs a /team command as the viewer, then shows a menu again with fresh data. */
    private void run(String command, Mode next) {
        viewer.performCommand(command);
        reopen(next);
    }

    private void reopen(Mode next) {
        Bukkit.getScheduler().runTask(plugin, () -> new TeamMenu(plugin, viewer, next).open());
    }

    private void set(int slot, Material mat, String name, List<String> lore, Consumer<ClickType> action) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plain(name));
        if (!lore.isEmpty()) meta.lore(lore.stream().map(TeamMenu::plain).toList());
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES); // no "7 Attack Damage" lines on swords
        item.setItemMeta(meta);
        inventory.setItem(slot, item);
        if (action != null) actions.put(slot, action);
    }

    private static Component plain(String mini) {
        return MM.deserialize(mini).decoration(TextDecoration.ITALIC, false);
    }
}
