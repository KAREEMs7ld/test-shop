package me.shop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** /team and /tc */
public class TeamCommand implements CommandExecutor, TabCompleter {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final long INVITE_MS = 60_000L;

    private final ShopPlugin plugin;
    private final TeamManager teams;

    public TeamCommand(ShopPlugin plugin) {
        this.plugin = plugin;
        this.teams = plugin.teams();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Players only.");
            return true;
        }
        if (cmd.getName().equalsIgnoreCase("tc")) {
            teamChat(p, args);
            return true;
        }
        if (args.length == 0) {
            help(p);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create" -> create(p, args);
            case "invite" -> invite(p, args);
            case "accept" -> accept(p);
            case "deny" -> deny(p);
            case "leave" -> leave(p);
            case "kick" -> kick(p, args);
            case "disband" -> disband(p);
            case "info" -> info(p, args);
            case "list" -> list(p);
            case "chat" -> teamChat(p, new String[0]);
            case "pvp" -> pvp(p, args);
            case "help", "?" -> help(p);
            case "gui", "menu" -> new TeamMenu(plugin, p, TeamMenu.Mode.MAIN).open();
            default -> help(p);
        }
        return true;
    }

    // ---------- subcommands ----------

    private void create(Player p, String[] args) {
        if (teams.teamOf(p.getUniqueId()) != null) { msg(p, "<red>You are already in a team. Use /team leave first."); return; }
        if (args.length < 2) { msg(p, "<red>Usage: /team create <name>"); return; }
        if (!TeamManager.validName(args[1])) { msg(p, "<red>Team name must be 3-12 letters, numbers or _."); return; }
        if (teams.get(args[1]) != null) { msg(p, "<red>That team name is taken."); return; }
        TeamManager.Team t = teams.create(args[1], p.getUniqueId());
        msg(p, "<green>Team <white>" + t.name + "<green> created. Invite players with <white>/team invite <player>");
    }

    private void invite(Player p, String[] args) {
        TeamManager.Team t = teams.teamOf(p.getUniqueId());
        if (t == null) { msg(p, "<red>You are not in a team."); return; }
        if (!t.owner.equals(p.getUniqueId())) { msg(p, "<red>Only the team owner can invite."); return; }
        if (args.length < 2) { msg(p, "<red>Usage: /team invite <player>"); return; }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) { msg(p, "<red>Player is not online."); return; }
        if (target.equals(p)) { msg(p, "<red>You can't invite yourself."); return; }
        if (teams.teamOf(target.getUniqueId()) != null) { msg(p, "<red>" + target.getName() + " is already in a team."); return; }
        if (t.members.size() >= teams.maxSize()) { msg(p, "<red>Your team is full (" + teams.maxSize() + ")."); return; }
        teams.invite(target.getUniqueId(), new TeamManager.Invite(t.name, p.getUniqueId(), System.currentTimeMillis() + INVITE_MS));
        msg(p, "<green>Invited <white>" + target.getName() + "<green>. The invite lasts 60 seconds.");
        msg(target, "<aqua>" + p.getName() + "<gray> invited you to team <white>" + t.name
                + "<gray>. Type <green>/team accept<gray> or <red>/team deny<gray>.");
    }

    private void accept(Player p) {
        TeamManager.Invite inv = teams.pendingInvite(p.getUniqueId());
        if (inv == null) { msg(p, "<red>You have no pending invite."); return; }
        if (teams.teamOf(p.getUniqueId()) != null) { msg(p, "<red>You are already in a team."); return; }
        TeamManager.Team t = teams.get(inv.team());
        if (t == null) { teams.clearInvite(p.getUniqueId()); msg(p, "<red>That team no longer exists."); return; }
        if (t.members.size() >= teams.maxSize()) { msg(p, "<red>That team is full."); return; }
        teams.addMember(t, p.getUniqueId());
        teams.broadcast(t, "<green>" + p.getName() + "<gray> joined the team!");
    }

    private void deny(Player p) {
        TeamManager.Invite inv = teams.pendingInvite(p.getUniqueId());
        if (inv == null) { msg(p, "<red>You have no pending invite."); return; }
        teams.clearInvite(p.getUniqueId());
        msg(p, "<gray>Invite declined.");
        Player inviter = Bukkit.getPlayer(inv.inviter());
        if (inviter != null) msg(inviter, "<red>" + p.getName() + " declined your invite.");
    }

    private void leave(Player p) {
        TeamManager.Team t = teams.teamOf(p.getUniqueId());
        if (t == null) { msg(p, "<red>You are not in a team."); return; }
        boolean wasOwner = t.owner.equals(p.getUniqueId());
        teams.removeMember(t, p.getUniqueId());
        msg(p, "<gray>You left team <white>" + t.name + "<gray>.");
        if (!t.members.isEmpty()) {
            teams.broadcast(t, "<red>" + p.getName() + "<gray> left the team."
                    + (wasOwner ? " <yellow>" + TeamManager.nameOf(t.owner) + "<gray> is the new owner." : ""));
        }
    }

    private void kick(Player p, String[] args) {
        TeamManager.Team t = teams.teamOf(p.getUniqueId());
        if (t == null) { msg(p, "<red>You are not in a team."); return; }
        if (!t.owner.equals(p.getUniqueId())) { msg(p, "<red>Only the team owner can kick."); return; }
        if (args.length < 2) { msg(p, "<red>Usage: /team kick <player>"); return; }
        UUID target = null;
        for (UUID id : t.members) {
            if (TeamManager.nameOf(id).equalsIgnoreCase(args[1])) { target = id; break; }
        }
        if (target == null) { msg(p, "<red>That player is not in your team."); return; }
        if (target.equals(p.getUniqueId())) { msg(p, "<red>Use /team disband to close your team."); return; }
        teams.removeMember(t, target);
        teams.broadcast(t, "<red>" + TeamManager.nameOf(target) + "<gray> was kicked from the team.");
        Player kicked = Bukkit.getPlayer(target);
        if (kicked != null) msg(kicked, "<red>You were kicked from team " + t.name + ".");
    }

    private void disband(Player p) {
        TeamManager.Team t = teams.teamOf(p.getUniqueId());
        if (t == null) { msg(p, "<red>You are not in a team."); return; }
        if (!t.owner.equals(p.getUniqueId())) { msg(p, "<red>Only the team owner can disband."); return; }
        teams.broadcast(t, "<red>Team <white>" + t.name + "<red> was disbanded.");
        teams.disband(t);
    }

    private void info(Player p, String[] args) {
        TeamManager.Team t = args.length > 1 ? teams.get(args[1]) : teams.teamOf(p.getUniqueId());
        if (t == null) { msg(p, args.length > 1 ? "<red>Team not found." : "<red>You are not in a team."); return; }
        StringBuilder sb = new StringBuilder();
        for (UUID id : t.members) {
            if (sb.length() > 0) sb.append("<gray>, ");
            boolean online = Bukkit.getPlayer(id) != null;
            sb.append(online ? "<green>" : "<red>").append(TeamManager.nameOf(id));
            if (id.equals(t.owner)) sb.append(" <yellow>(owner)");
        }
        msg(p, "<aqua>Team <white>" + t.name + "<gray> (" + t.members.size() + "/" + teams.maxSize() + ")");
        msg(p, "<gray>Members: " + sb);
        msg(p, "<gray>Team PvP: " + (t.pvp ? "<red>enabled" : "<green>disabled"));
    }

    private void list(Player p) {
        if (teams.all().isEmpty()) { msg(p, "<gray>There are no teams yet."); return; }
        msg(p, "<aqua>Teams:");
        for (TeamManager.Team t : teams.all()) {
            msg(p, "<gray>- <white>" + t.name + "<gray> (" + t.members.size() + " members)");
        }
    }

    private void pvp(Player p, String[] args) {
        TeamManager.Team t = teams.teamOf(p.getUniqueId());
        if (t == null) { msg(p, "<red>You are not in a team."); return; }
        if (args.length < 2 || args[1].equalsIgnoreCase("status")) {
            msg(p, "<gray>Team PvP is " + (t.pvp ? "<red>enabled" : "<green>disabled") + "<gray>. Use /team pvp <enable|disable>");
            return;
        }
        if (!t.owner.equals(p.getUniqueId())) { msg(p, "<red>Only the team owner can change team PvP."); return; }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "enable", "on" -> {
                teams.setPvp(t, true);
                teams.broadcast(t, "<red>Team PvP is now enabled. <gray>Teammates can hurt each other.");
            }
            case "disable", "off" -> {
                teams.setPvp(t, false);
                teams.broadcast(t, "<green>Team PvP is now disabled. <gray>Teammates can't hurt each other.");
            }
            default -> msg(p, "<red>Usage: /team pvp <enable|disable>");
        }
    }

    private void teamChat(Player p, String[] args) {
        if (teams.teamOf(p.getUniqueId()) == null) { msg(p, "<red>You are not in a team."); return; }
        if (args.length == 0) {
            boolean on = teams.toggleChat(p.getUniqueId());
            msg(p, on ? "<aqua>Team chat <green>ON<aqua>. Everything you type goes to your team."
                    : "<aqua>Team chat <red>OFF<aqua>. You are back in public chat.");
            return;
        }
        teams.chat(p, Component.text(String.join(" ", args)));
    }

    private void help(Player p) {
        msg(p, "<dark_gray><strikethrough>        </strikethrough> <aqua><bold>Team Help</bold> <dark_gray><strikethrough>        </strikethrough>");
        line(p, "/team gui", "open the team menu");
        line(p, "/team create <name>", "create a team (3-12 letters, numbers or _)");
        line(p, "/team invite <player>", "invite a player (owner)");
        line(p, "/team accept", "accept an invite");
        line(p, "/team deny", "decline an invite");
        line(p, "/team leave", "leave your team");
        line(p, "/team kick <player>", "kick a member (owner)");
        line(p, "/team disband", "delete your team (owner)");
        line(p, "/team info [team]", "show a team's members and PvP state");
        line(p, "/team list", "list every team");
        line(p, "/team pvp <enable|disable>", "let teammates hurt each other (owner)");
        line(p, "/team chat", "toggle team chat");
        line(p, "/tc <message>", "send one message to your team");
        msg(p, "<dark_gray>Invites last 60 seconds. Teammates can't hurt each other by default.");
    }

    private void line(Player p, String command, String what) {
        msg(p, "<aqua>" + command + " <dark_gray>- <gray>" + what);
    }

    private void msg(CommandSender to, String mini) {
        to.sendMessage(MM.deserialize(mini));
    }

    // ---------- tab completion ----------

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (cmd.getName().equalsIgnoreCase("tc")) return out;
        if (args.length == 1) {
            for (String s : List.of("create", "invite", "accept", "deny", "leave", "kick", "disband", "info", "list", "chat", "pvp", "gui", "help")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 2) {
            String a = args[1].toLowerCase(Locale.ROOT);
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "invite" -> {
                    for (Player o : Bukkit.getOnlinePlayers()) {
                        if (o.getName().toLowerCase(Locale.ROOT).startsWith(a)) out.add(o.getName());
                    }
                }
                case "kick" -> {
                    if (sender instanceof Player p) {
                        TeamManager.Team t = teams.teamOf(p.getUniqueId());
                        if (t != null) {
                            for (UUID id : t.members) {
                                String n = TeamManager.nameOf(id);
                                if (n.toLowerCase(Locale.ROOT).startsWith(a)) out.add(n);
                            }
                        }
                    }
                }
                case "info" -> {
                    for (TeamManager.Team t : teams.all()) {
                        if (t.name.toLowerCase(Locale.ROOT).startsWith(a)) out.add(t.name);
                    }
                }
                case "pvp" -> {
                    for (String s : List.of("enable", "disable", "status")) {
                        if (s.startsWith(a)) out.add(s);
                    }
                }
                default -> { }
            }
        }
        return out;
    }
}
