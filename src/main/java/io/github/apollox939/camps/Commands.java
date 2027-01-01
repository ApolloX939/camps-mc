package io.github.apollox939.camps;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/**
 * /camp_recover [id] [player]: get the item of a packed camp of yours back (without an ID: lists them).
 * /camp_transfer &lt;player&gt; (also /camp-transfer): offer the camp you're in to someone; they accept or decline.
 * /camp_give &lt;id&gt; [player], /camps_admin, /camps give &lt;item&gt; [player] [amount], /camps reload, /camps export
 * &lt;code&gt;, /camps import &lt;file&gt;: admins.
 */
public final class Commands implements TabExecutor {
    private final CampsPlugin plugin;
    private final Offers offers = new Offers();

    public Commands(CampsPlugin plugin) {
        this.plugin = plugin;
    }

    private static boolean err(CommandSender s, String msg) {
        s.sendMessage(Component.text(msg, NamedTextColor.RED));
        return true;
    }

    private static void ok(CommandSender s, String msg) {
        s.sendMessage(Component.text(msg, NamedTextColor.GREEN));
    }

    private static Integer number(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The named player, or the sender. Null (and a message) if neither works. */
    private static Player target(CommandSender s, String[] args, int at) {
        if (args.length > at) {
            Player p = Bukkit.getPlayerExact(args[at]);
            if (p == null) s.sendMessage(Component.text(args[at] + " isn't online.", NamedTextColor.RED));
            return p;
        }
        if (s instanceof Player p) return p;
        s.sendMessage(Component.text("Name a player.", NamedTextColor.RED));
        return null;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        boolean admin = s.hasPermission(CampsPlugin.ADMIN);
        switch (cmd.getName()) {
            case "camp_recover" -> {
                if (args.length > 1 && !admin) return err(s, "Only admins can recover someone else's camp.");
                Player to = target(s, args, 1);
                if (to == null) return true;
                if (args.length == 0) {
                    List<String> packed = new ArrayList<>();
                    for (Camp c : plugin.store().all()) {
                        if (c.isOwner(to.getUniqueId()) && !c.isPlaced()) packed.add(c.id + " (" + c.name + ")");
                    }
                    if (packed.isEmpty()) return err(s, "You have no packed camps.");
                    ok(s, "Your packed camps: " + String.join(", ", packed) + ". /camp_recover <id> gets one back.");
                    return true;
                }
                Integer id = number(args[0]);
                Camp c = id == null ? null : plugin.store().get(id);
                if (c == null) return err(s, "There's no camp " + args[0] + ".");
                if (!admin && !c.isOwner(to.getUniqueId())) return err(s, "That camp isn't yours.");
                if (c.isPlaced()) return err(s, "That camp is set up at " + c.world + " " + c.x + ", " + c.y + ", "
                        + c.z + ": sneak-punch its camp node to pack it up.");
                CampService.give(to, plugin.items().camp(c));
                ok(s, "Gave " + to.getName() + " camp " + c.id + " (" + c.name + ").");
            }
            case "camp_transfer" -> {
                if (!(s instanceof Player p)) return err(s, "Only players can transfer a camp.");
                if (args.length != 1) return false;
                if (args[0].equalsIgnoreCase("accept")) return accept(p);
                if (args[0].equalsIgnoreCase("decline")) return decline(p);
                return offer(p, args[0]);
            }
            case "camp_give" -> {
                if (args.length == 0) return false;
                Integer id = number(args[0]);
                Camp c = id == null ? null : plugin.store().get(id);
                if (c == null) return err(s, "There's no camp " + args[0] + ".");
                Player to = target(s, args, 1);
                if (to == null) return true;
                CampService.give(to, plugin.items().camp(c));
                ok(s, "Gave " + to.getName() + " camp " + c.id + (c.isPlaced() ? " (it's set up, so it can't be"
                        + " placed until it's packed)." : "."));
            }
            case "camps_admin" -> {
                if (!(s instanceof Player p)) return err(s, "Only players can open it.");
                new AdminMenu(plugin, p, 0).open();
            }
            case "camps" -> {
                if (args.length >= 1 && args[0].equalsIgnoreCase("reload")) {
                    plugin.reloadConfig();
                    ok(s, "Camps settings reloaded.");
                    return true;
                }
                if (args.length == 2 && args[0].equalsIgnoreCase("export")) return export(s, args[1]);
                if (args.length == 2 && args[0].equalsIgnoreCase("import")) return importFile(s, args[1]);
                if (args.length < 2 || !args[0].equalsIgnoreCase("give")) return false;
                CampItems.Kind kind = CampItems.Kind.byId(args[1]);
                if (kind == null || !CampItems.Kind.given().contains(kind)) return err(s, "Items: " + kinds());
                Player to = target(s, args, 2);
                if (to == null) return true;
                Integer n = args.length > 3 ? number(args[3]) : Integer.valueOf(1);
                if (n == null || n < 1 || n > 64) return err(s, "The amount is 1 to 64.");
                CampService.give(to, plugin.items().make(kind, n));
                ok(s, "Gave " + to.getName() + " " + n + " " + kind.title + ".");
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Offers the camp the player is in to another player. */
    private boolean offer(Player p, String name) {
        Camp c = plugin.store().at(p.getWorld().getName(), p.getLocation().getBlockX(), p.getLocation().getBlockY(),
                p.getLocation().getBlockZ());
        if (c == null) return err(p, "Stand in the camp you want to give away (set it up first if it's packed).");
        if (!c.isOwner(p.getUniqueId())) return err(p, "Only " + c.ownerName + " can transfer this camp.");
        Player to = Bukkit.getPlayerExact(name);
        if (to == null || !p.canSee(to)) return err(p, name + " isn't online.");
        if (to == p) return err(p, "It's your camp already.");
        if (!offers.make(to.getUniqueId(), p.getUniqueId(), c.id, System.currentTimeMillis())) {
            return err(p, to.getName() + " has another camp offer to answer. Try again in a minute.");
        }
        ok(p, "Offered " + c.name + " to " + to.getName() + ", with everything in it. They have a minute to accept.");
        to.sendMessage(Component.text(p.getName() + " wants to give you their camp " + c.name + " at " + c.world + " "
                + c.x + ", " + c.y + ", " + c.z + ". " + p.getName() + " and its members will still be able to build in"
                + " it, unless you remove them.", NamedTextColor.AQUA));
        String land = plugin.camps().landDenies(to, c);
        if (land != null) {
            to.sendMessage(Component.text("You can't build where it is (" + land + "), so you'd have to pack it up and"
                    + " move it.", NamedTextColor.YELLOW));
        }
        to.sendMessage(Component.text("[Accept]", NamedTextColor.GREEN)
                .clickEvent(ClickEvent.runCommand("/camp_transfer accept"))
                .append(Component.text("  "))
                .append(Component.text("[Decline]", NamedTextColor.RED)
                        .clickEvent(ClickEvent.runCommand("/camp_transfer decline")))
                .append(Component.text("  (or /camp-transfer accept)", NamedTextColor.GRAY)));
        return true;
    }

    private boolean accept(Player p) {
        Offers.Offer o = offers.take(p.getUniqueId(), System.currentTimeMillis());
        if (o == null) return err(p, "You have no camp offer, or it ran out.");
        Camp c = plugin.store().get(o.camp());
        Player from = Bukkit.getPlayer(o.from());
        if (from == null) return err(p, "They left, so the camp stays theirs.");
        if (c == null || !c.isPlaced() || !c.isOwner(o.from())) return err(p, "That camp can't be transferred anymore.");
        String why = c.transferTo(p.getUniqueId(), p.getName());
        if (why != null) {
            err(from, p.getName() + " accepted, but the camp can't be transferred: " + why + ".");
            return err(p, "It can't be transferred: " + why + ".");
        }
        plugin.store().save(c);
        plugin.prompts().forget(from);          // no more managing it from a menu or question still open
        from.closeInventory();
        ok(from, p.getName() + " owns " + c.name + " now. You can still build in it.");
        ok(p, c.name + " is yours. Right-click its camp node to manage it.");
        plugin.getLogger().info("Camp " + c.id + " transferred from " + from.getName() + " to " + p.getName());
        return true;
    }

    private boolean decline(Player p) {
        Offers.Offer o = offers.take(p.getUniqueId(), System.currentTimeMillis());
        if (o == null) return err(p, "You have no camp offer, or it ran out.");
        ok(p, "Declined.");
        Player from = Bukkit.getPlayer(o.from());
        if (from != null) err(from, p.getName() + " doesn't want the camp.");
        return true;
    }

    private java.io.File exports() {
        return new java.io.File(plugin.getDataFolder(), "exports");
    }

    private boolean export(CommandSender s, String arg) {
        String code = CampCodes.normalize(arg);
        if (!plugin.codes().exists(code)) return err(s, "There's no camp code " + arg + ".");
        java.io.File out = new java.io.File(exports(), CampCodes.pretty(code) + ".camp");
        try {
            plugin.codes().export(code, out);
        } catch (java.io.IOException e) {
            return err(s, "It couldn't be exported: " + e.getMessage());
        }
        ok(s, "Exported to plugins/" + plugin.getName() + "/exports/" + out.getName()
                + ". On another server, put it in the same folder there and use /camps import " + out.getName());
        return true;
    }

    private boolean importFile(CommandSender s, String name) {
        if (!name.matches("[A-Za-z0-9._-]+") || name.contains("..")) return err(s, "Give just the file's name.");
        java.io.File in = new java.io.File(exports(), name);
        if (!in.isFile()) return err(s, "There's no " + name + " in plugins/" + plugin.getName() + "/exports/.");
        try {
            String code = plugin.codes().importFile(in);
            ok(s, "Imported as code " + CampCodes.pretty(code) + ": paste it with the Camp Data Tool.");
        } catch (java.io.IOException e) {
            return err(s, "It couldn't be imported: " + e.getMessage());
        }
        return true;
    }

    private static String kinds() {
        List<String> k = new ArrayList<>();
        for (CampItems.Kind kind : CampItems.Kind.given()) k.add(kind.id());
        return String.join(", ", k);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase();
        if (cmd.getName().equals("camps")) {
            if (args.length == 1) out.addAll(List.of("give", "reload", "export", "import"));
            else if (args.length == 2 && args[0].equalsIgnoreCase("import")) {
                String[] files = exports().list((d, n) -> n.endsWith(".camp"));
                if (files != null) out.addAll(List.of(files));
            }
            else if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
                for (CampItems.Kind k : CampItems.Kind.given()) out.add(k.id());
            } else if (args.length == 3) players(out);
        } else if (cmd.getName().equals("camp_transfer")) {
            if (args.length == 1) players(out);
        } else if (cmd.getName().equals("camp_recover") || cmd.getName().equals("camp_give")) {
            if (args.length == 1) {
                for (Camp c : plugin.store().all()) {
                    if (s.hasPermission(CampsPlugin.ADMIN)
                            || (s instanceof Player p && c.isOwner(p.getUniqueId()) && !c.isPlaced())) {
                        out.add(Integer.toString(c.id));
                    }
                }
            } else if (args.length == 2 && s.hasPermission(CampsPlugin.ADMIN)) players(out);
        }
        out.removeIf(o -> !o.toLowerCase().startsWith(last));
        return out;
    }

    private static void players(List<String> out) {
        for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
    }
}
