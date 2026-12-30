package io.github.apollox939.camps;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntitySnapshot;
import org.bukkit.entity.Player;
import org.bukkit.structure.Structure;
import org.bukkit.structure.StructureManager;
import org.bukkit.util.BlockVector;
import org.bukkit.util.BoundingBox;

/**
 * Saves a box of the world to files and puts it back: the blocks with everything in them (chests, furnaces, signs...)
 * as a structure (&lt;name&gt;.nbt), and the entities in it (animals, item frames, items on the ground...) with all
 * their data (&lt;name&gt;.entities.yml). An entity belongs to the box its feet are in; riders go with what they
 * ride. Players are never saved or removed.
 */
public final class Region {
    private static final Random RANDOM = new Random();

    private Region() {}

    public static void save(World w, Box b, File folder, String name) throws IOException {
        StructureManager sm = Bukkit.getStructureManager();
        Structure s = sm.createStructure();
        s.fill(new Location(w, b.minX(), b.minY(), b.minZ()), new BlockVector(b.sizeX(), b.sizeY(), b.sizeZ()), false);
        sm.saveStructure(new File(folder, name + ".nbt"), s);
        YamlConfiguration yml = new YamlConfiguration();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Entity e : entities(w, b)) {
            EntitySnapshot snap = e.createSnapshot();
            if (snap == null) continue;
            Location l = e.getLocation();
            list.add(Map.of("data", snap.getAsString(), "x", l.getX() - b.minX(), "y", l.getY() - b.minY(),
                    "z", l.getZ() - b.minZ(), "yaw", (double) l.getYaw(), "pitch", (double) l.getPitch()));
        }
        yml.set("entities", list);
        yml.save(new File(folder, name + ".entities.yml"));
    }

    public static boolean exists(File folder, String name) {
        return new File(folder, name + ".nbt").exists();
    }

    /** Puts a saved box back with its corner at b's corner. */
    public static void place(World w, Box b, File folder, String name) throws IOException {
        Structure s = Bukkit.getStructureManager().loadStructure(new File(folder, name + ".nbt"));
        s.place(new Location(w, b.minX(), b.minY(), b.minZ()), false, StructureRotation.NONE, Mirror.NONE, 0, 1f,
                RANDOM);
        File ents = new File(folder, name + ".entities.yml");
        if (!ents.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(ents);
        for (Map<?, ?> m : yml.getMapList("entities")) {
            try {
                EntitySnapshot snap = Bukkit.getEntityFactory().createEntitySnapshot((String) m.get("data"));
                Location l = new Location(w, b.minX() + num(m.get("x")), b.minY() + num(m.get("y")),
                        b.minZ() + num(m.get("z")), (float) num(m.get("yaw")), (float) num(m.get("pitch")));
                snap.createEntity(l);
            } catch (RuntimeException e) {
                Bukkit.getLogger().warning("[Camps] Couldn't put an entity back: " + e);
            }
        }
    }

    public static void delete(File folder, String name) {
        new File(folder, name + ".nbt").delete();
        new File(folder, name + ".entities.yml").delete();
    }

    public static void move(File from, String fromName, File to, String toName) throws IOException {
        for (String ext : new String[] {".nbt", ".entities.yml"}) {
            File f = new File(from, fromName + ext);
            if (f.exists()) {
                java.nio.file.Files.move(f.toPath(), new File(to, toName + ext).toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    public static void copy(File from, String fromName, File to, String toName) throws IOException {
        for (String ext : new String[] {".nbt", ".entities.yml"}) {
            File f = new File(from, fromName + ext);
            if (f.exists()) {
                java.nio.file.Files.copy(f.toPath(), new File(to, toName + ext).toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    /** Takes everything out of the box: its entities, then its blocks (without drops or block updates). */
    public static void clear(World w, Box b) {
        for (Entity e : entities(w, b)) {
            for (Entity p : e.getPassengers()) {
                if (!(p instanceof Player)) p.remove();
            }
            e.remove();
        }
        for (int y = b.maxY(); y >= b.minY(); y--) {
            for (int x = b.minX(); x <= b.maxX(); x++) {
                for (int z = b.minZ(); z <= b.maxZ(); z++) {
                    var block = w.getBlockAt(x, y, z);
                    if (block.getType() != Material.AIR) block.setType(Material.AIR, false);
                }
            }
        }
    }

    /** The entities whose feet are in the box and that don't ride anything, players left out. */
    public static List<Entity> entities(World w, Box b) {
        BoundingBox bb = new BoundingBox(b.minX(), b.minY(), b.minZ(), b.maxX() + 1, b.maxY() + 1, b.maxZ() + 1);
        List<Entity> out = new ArrayList<>();
        for (Entity e : w.getNearbyEntities(bb.clone().expand(2))) {
            if (e instanceof Player || e.getVehicle() != null || hasPlayer(e)) continue;
            Location l = e.getLocation();
            if (b.contains(l.getBlockX(), l.getBlockY(), l.getBlockZ())) out.add(e);
        }
        return out;
    }

    private static boolean hasPlayer(Entity e) {
        for (Entity p : e.getPassengers()) {
            if (p instanceof Player || hasPlayer(p)) return true;
        }
        return false;
    }

    private static double num(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0;
    }
}
