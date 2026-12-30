package io.github.apollox939.camps;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Particles: a camp's area (its box edges, for the player who punched its camp node, for a minute) and its air
 * shield (faint specks in the camp's color on its walls and ceiling, when the camp shows it).
 */
public final class Visuals implements Runnable {
    private static final long FRAME_MS = 60_000;
    private static final int SHIELD_RANGE = 48;
    private static final int MAX_SPECKS = 800;

    private final CampsPlugin plugin;
    /** Who sees which camp's area, until when. */
    private final Map<UUID, Map<Integer, Long>> frames = new HashMap<>();

    public Visuals(CampsPlugin plugin) {
        this.plugin = plugin;
    }

    public void toggleFrame(Player p, Camp c) {
        Map<Integer, Long> mine = frames.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>());
        if (mine.remove(c.id) != null) {
            p.sendActionBar(Component.text("Hiding the area of " + c.name, NamedTextColor.GRAY));
        } else {
            mine.put(c.id, System.currentTimeMillis() + FRAME_MS);
            int w = c.box().sizeX();
            p.sendActionBar(Component.text("The area of " + c.name + " (" + w + "x" + w + ")", NamedTextColor.AQUA));
        }
    }

    /** The camp was packed up: nobody sees it any more. */
    public void forget(Camp c) {
        for (Map<Integer, Long> m : frames.values()) m.remove(c.id);
    }

    @Override
    public void run() {
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, Map<Integer, Long>>> it = frames.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Map<Integer, Long>> e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            e.getValue().values().removeIf(until -> until < now);
            if (p == null || e.getValue().isEmpty()) {
                it.remove();
                continue;
            }
            for (int id : e.getValue().keySet()) {
                Camp c = plugin.store().get(id);
                if (c != null && c.isPlaced() && p.getWorld().getName().equals(c.world)) frame(p, c);
            }
        }
        if (!plugin.airShield()) return;
        for (Camp c : plugin.store().placed()) {
            if (!c.showShield || c.cube) continue;
            World w = Bukkit.getWorld(c.world);
            if (w == null || !w.isChunkLoaded(c.x >> 4, c.z >> 4)) continue;
            shield(w, c);
        }
    }

    private static Particle.DustOptions dust(Camp c, float size) {
        Color col = c.color.getColor();
        return new Particle.DustOptions(col, size);
    }

    /** The 12 edges of the camp's box, one speck a block. */
    private void frame(Player p, Camp c) {
        Box b = c.box();
        Particle.DustOptions d = dust(c, 1.0f);
        double x0 = b.minX(), y0 = b.minY(), z0 = b.minZ();
        double x1 = b.maxX() + 1, y1 = b.maxY() + 1, z1 = b.maxZ() + 1;
        World w = p.getWorld();
        for (double x = x0; x <= x1; x++) {
            for (double y : new double[] {y0, y1}) {
                for (double z : new double[] {z0, z1}) p.spawnParticle(Particle.DUST, new Location(w, x, y, z), 1, d);
            }
        }
        for (double z = z0; z <= z1; z++) {
            for (double y : new double[] {y0, y1}) {
                for (double x : new double[] {x0, x1}) p.spawnParticle(Particle.DUST, new Location(w, x, y, z), 1, d);
            }
        }
        for (double y = y0; y <= y1; y++) {
            for (double x : new double[] {x0, x1}) {
                for (double z : new double[] {z0, z1}) p.spawnParticle(Particle.DUST, new Location(w, x, y, z), 1, d);
            }
        }
    }

    /** A few faint specks scattered over the walls and ceiling, for players near the camp. */
    private void shield(World w, Camp c) {
        Box b = c.box();
        Location mid = new Location(w, c.x + 0.5, c.y + b.sizeY() / 2.0, c.z + 0.5);
        double r = SHIELD_RANGE + b.sizeX();
        java.util.List<Player> near = new java.util.ArrayList<>();
        for (Player p : w.getPlayers()) {
            if (p.getLocation().distanceSquared(mid) < r * r) near.add(p);
        }
        if (near.isEmpty()) return;
        Particle.DustOptions d = dust(c, 1.0f);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double x0 = b.minX(), x1 = b.maxX() + 1, z0 = b.minZ(), z1 = b.maxZ() + 1;
        double y0 = b.minY() + 1, y1 = b.maxY() + 1;
        // about one speck for every 4 blocks of wall and ceiling, each run (twice a second)
        int area = 4 * b.sizeX() * (b.sizeY() - 1) + b.sizeX() * b.sizeZ();
        int specks = Math.min(MAX_SPECKS, area / 4);
        for (int i = 0; i < specks; i++) {
            double x, y, z;
            switch (rnd.nextInt(5)) {
                case 0 -> { x = x0; y = rnd.nextDouble(y0, y1); z = rnd.nextDouble(z0, z1); }
                case 1 -> { x = x1; y = rnd.nextDouble(y0, y1); z = rnd.nextDouble(z0, z1); }
                case 2 -> { z = z0; y = rnd.nextDouble(y0, y1); x = rnd.nextDouble(x0, x1); }
                case 3 -> { z = z1; y = rnd.nextDouble(y0, y1); x = rnd.nextDouble(x0, x1); }
                default -> { y = y1; x = rnd.nextDouble(x0, x1); z = rnd.nextDouble(z0, z1); }
            }
            Location l = new Location(w, x, y, z);
            for (Player p : near) p.spawnParticle(Particle.DUST, l, 1, d);
        }
    }
}
