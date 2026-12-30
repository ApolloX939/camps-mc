package io.github.apollox939.camps;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Whether a player may build everywhere in a box, as the protection plugins on the server see it: GriefPrevention
 * claims, WorldGuard regions and BentoBox islands, each only if it's installed (read through reflection, so the
 * plugin needs none of them). Every column of the box is checked at its floor, middle and top.
 */
public final class BuildCheck {
    private final Logger log;
    private Hook gp, wg, bento;

    private interface Hook {
        /** null if the player may build here, else why not. */
        String deny(Player p, Location l) throws ReflectiveOperationException;
    }

    public BuildCheck(Logger log) {
        this.log = log;
        if (enabled("GriefPrevention")) gp = griefPrevention();
        if (enabled("WorldGuard")) wg = worldGuard();
        if (enabled("BentoBox")) bento = bentoBox();
    }

    private static boolean enabled(String name) {
        return Bukkit.getPluginManager().isPluginEnabled(name);
    }

    /** null if the player may build in the whole box, else why not. */
    public String deny(Player p, World w, Box b) {
        int[] ys = {b.minY(), (b.minY() + b.maxY()) / 2, b.maxY()};
        for (int x = b.minX(); x <= b.maxX(); x++) {
            for (int z = b.minZ(); z <= b.maxZ(); z++) {
                for (int y : ys) {
                    Location l = new Location(w, x, y, z);
                    for (Hook h : new Hook[] {gp, wg, bento}) {
                        if (h == null) continue;
                        try {
                            String why = h.deny(p, l);
                            if (why != null) return why;
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            log.warning("Protection check failed, turning it off: " + e);
                            if (h == gp) gp = null;
                            if (h == wg) wg = null;
                            if (h == bento) bento = null;
                        }
                    }
                }
            }
        }
        return null;
    }

    private Hook griefPrevention() {
        try {
            Class<?> c = Class.forName("me.ryanhamshire.GriefPrevention.GriefPrevention");
            Object gpi = c.getField("instance").get(null);
            Method allow = c.getMethod("allowBuild", Player.class, Location.class);
            return (p, l) -> allow.invoke(gpi, p, l) == null ? null : "it's in someone else's claim";
        } catch (ReflectiveOperationException e) {
            log.warning("GriefPrevention found but not usable: " + e);
            return null;
        }
    }

    private Hook worldGuard() {
        try {
            Class<?> wgp = Class.forName("com.sk89q.worldguard.bukkit.WorldGuardPlugin");
            Object plugin = wgp.getMethod("inst").invoke(null);
            Method wrap = wgp.getMethod("wrapPlayer", Player.class);
            Class<?> adapter = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            Method adaptLoc = adapter.getMethod("adapt", Location.class);
            Method adaptWorld = adapter.getMethod("adapt", World.class);
            Class<?> wgc = Class.forName("com.sk89q.worldguard.WorldGuard");
            // (methods looked up on WorldGuard's public types: the classes behind them may not be public)
            Class<?> platformC = Class.forName("com.sk89q.worldguard.internal.platform.WorldGuardPlatform");
            Object platform = wgc.getMethod("getPlatform").invoke(wgc.getMethod("getInstance").invoke(null));
            Class<?> containerC = Class.forName("com.sk89q.worldguard.protection.regions.RegionContainer");
            Object container = platformC.getMethod("getRegionContainer").invoke(platform);
            Object query = containerC.getMethod("createQuery").invoke(container);
            Class<?> queryC = Class.forName("com.sk89q.worldguard.protection.regions.RegionQuery");
            Class<?> sessionsC = Class.forName("com.sk89q.worldguard.session.SessionManager");
            Object sessions = platformC.getMethod("getSessionManager").invoke(platform);
            Class<?> weLoc = Class.forName("com.sk89q.worldedit.util.Location");
            Class<?> assoc = Class.forName("com.sk89q.worldguard.protection.association.RegionAssociable");
            Class<?> flag = Class.forName("com.sk89q.worldguard.protection.flags.StateFlag");
            Method testBuild = queryC.getMethod("testBuild", weLoc, assoc, flag.arrayType());
            Class<?> localPlayer = Class.forName("com.sk89q.worldguard.LocalPlayer");
            Class<?> weWorld = Class.forName("com.sk89q.worldedit.world.World");
            Method bypass = sessionsC.getMethod("hasBypass", localPlayer, weWorld);
            Object noFlags = java.lang.reflect.Array.newInstance(flag, 0);
            return (p, l) -> {
                Object lp = wrap.invoke(plugin, p);
                if ((Boolean) bypass.invoke(sessions, lp, adaptWorld.invoke(null, l.getWorld()))) return null;
                return (Boolean) testBuild.invoke(query, adaptLoc.invoke(null, l), lp, noFlags) ? null
                        : "building isn't allowed there";
            };
        } catch (ReflectiveOperationException e) {
            log.warning("WorldGuard found but not usable: " + e);
            return null;
        }
    }

    private Hook bentoBox() {
        try {
            Class<?> bb = Class.forName("world.bentobox.bentobox.BentoBox");
            Object inst = bb.getMethod("getInstance").invoke(null);
            Object iwm = bb.getMethod("getIWM").invoke(inst);
            Object islands = bb.getMethod("getIslands").invoke(inst);
            Method inWorld = Class.forName("world.bentobox.bentobox.managers.IslandWorldManager")
                    .getMethod("inWorld", Location.class);
            Method islandAt = Class.forName("world.bentobox.bentobox.managers.IslandsManager")
                    .getMethod("getProtectedIslandAt", Location.class);
            Class<?> userC = Class.forName("world.bentobox.bentobox.api.user.User");
            Method user = userC.getMethod("getInstance", Player.class);
            Class<?> flagC = Class.forName("world.bentobox.bentobox.api.flags.Flag");
            Object place = Class.forName("world.bentobox.bentobox.lists.Flags").getField("PLACE_BLOCKS").get(null);
            Class<?> islandC = Class.forName("world.bentobox.bentobox.database.objects.Island");
            Method allowed = islandC.getMethod("isAllowed", userC, flagC);
            return (p, l) -> {
                if (!(Boolean) inWorld.invoke(iwm, l)) return null;
                Optional<?> island = (Optional<?>) islandAt.invoke(islands, l);
                if (island.isEmpty()) return "it isn't all on an island you can build on";
                return (Boolean) allowed.invoke(island.get(), user.invoke(null, p), place) ? null
                        : "it's on someone else's island";
            };
        } catch (ReflectiveOperationException e) {
            log.warning("BentoBox found but not usable: " + e);
            return null;
        }
    }
}
