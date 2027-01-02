package io.github.apollox939.camps;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntitySnapshot;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Player;
import org.bukkit.structure.Structure;
import org.bukkit.structure.StructureManager;
import org.bukkit.util.BlockVector;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/**
 * Saves a box of the world to files and puts it back: the blocks with everything in them (chests, furnaces, signs...)
 * as a structure (&lt;name&gt;.nbt), and the entities in it (animals, item frames, items on the ground...) with all
 * their data (&lt;name&gt;.entities.yml). An entity belongs to the box its feet are in; riders go with what they
 * ride. Players are never saved or removed.
 */
public final class Region {
    private Region() {}

    public static void save(World w, Box b, File folder, String name) throws IOException {
        StructureManager sm = Bukkit.getStructureManager();
        Structure s = sm.createStructure();
        s.fill(new Location(w, b.minX(), b.minY(), b.minZ()), new BlockVector(b.sizeX(), b.sizeY(), b.sizeZ()), false);
        sm.saveStructure(new File(folder, name + ".nbt"), s);
        YamlConfiguration yml = new YamlConfiguration();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Entity e : entities(w, b)) {
            Location l = e.getLocation();
            if (e instanceof Painting p) {
                l = paintingSpot(l.toVector(), p.getFacing(), p.getArt().getBlockWidth(), p.getArt().getBlockHeight())
                        .toLocation(w, l.getYaw(), l.getPitch());
            }
            if (e instanceof Hanging) {
                // A snapshot leaves out where it hangs, which way it faces, a frame's item and a painting's picture.
                list.add(entry("nbt", Base64.getEncoder().encodeToString(Bukkit.getUnsafe().serializeEntity(e)), l, b));
                continue;
            }
            EntitySnapshot snap = e.createSnapshot();
            if (snap != null) list.add(entry("data", snap.getAsString(), l, b));
        }
        yml.set("entities", list);
        yml.save(new File(folder, name + ".entities.yml"));
    }

    public static boolean exists(File folder, String name) {
        return new File(folder, name + ".nbt").exists();
    }

    /** A saved box (name) and the box it goes back into. */
    public record Piece(Box box, String name) {}

    /** Puts a saved box back with its corner at b's corner. */
    public static void place(World w, Box b, File folder, String name) throws IOException {
        place(w, folder, List.of(new Piece(b, name)));
    }

    /**
     * Puts saved boxes back, each with its corner at its box's corner; ones that weren't saved are skipped. The blocks
     * of every box go in first, exactly as they were saved and without block updates, so nothing that leans on a block
     * in another box or just outside them (a ladder, a door, a bed, a torch, a plant) breaks. The entities go in after
     * all the blocks, so a painting's wall or an armor stand's floor is already there.
     */
    public static void place(World w, File folder, List<Piece> pieces) throws IOException {
        List<Piece> found = new ArrayList<>();
        for (Piece p : pieces) {
            if (!exists(folder, p.name())) continue;
            Structure s = Bukkit.getStructureManager().loadStructure(new File(folder, p.name() + ".nbt"));
            placeBlocks(w, p.box(), s);
            found.add(p);
        }
        for (Piece p : found) placeEntities(w, p.box(), folder, p.name());
    }

    private static void placeBlocks(World w, Box b, Structure s) {
        if (s.getPalettes().isEmpty()) return;
        for (BlockState saved : s.getPalettes().get(0).getBlocks()) {
            Location l = new Location(w, b.minX() + saved.getX(), b.minY() + saved.getY(), b.minZ() + saved.getZ());
            saved.copy(l).update(true, false);
        }
    }

    private static void placeEntities(World w, Box b, File folder, String name) {
        File ents = new File(folder, name + ".entities.yml");
        if (!ents.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(ents);
        for (Map<?, ?> m : yml.getMapList("entities")) {
            try {
                Location l = new Location(w, b.minX() + num(m.get("x")), b.minY() + num(m.get("y")),
                        b.minZ() + num(m.get("z")), (float) num(m.get("yaw")), (float) num(m.get("pitch")));
                if (m.get("nbt") instanceof String nbt) {
                    Bukkit.getUnsafe().deserializeEntity(Base64.getDecoder().decode(nbt), w, false, false).spawnAt(l);
                } else {
                    Bukkit.getEntityFactory().createEntitySnapshot((String) m.get("data")).createEntity(l);
                }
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

    /** One saved entity: its data under key, and where it is in the box. */
    private static Map<String, Object> entry(String key, String data, Location l, Box b) {
        return Map.of(key, data, "x", l.getX() - b.minX(), "y", l.getY() - b.minY(), "z", l.getZ() - b.minZ(),
                "yaw", (double) l.getYaw(), "pitch", (double) l.getPitch());
    }

    /**
     * A point in the block a painting hangs from, given its middle, the way it faces and its size in blocks. Spawned
     * there, it hangs where it was; spawned at its middle, a painting an even number of blocks wide or high would move
     * half a block over and could fall off.
     */
    static Vector paintingSpot(Vector middle, BlockFace facing, int width, int height) {
        // An even number of blocks wide, its middle is half a block counterclockwise (seen from above) from the way
        // it faces; an even number high, half a block up.
        BlockFace ccw = switch (facing) {
            case NORTH -> BlockFace.WEST;
            case WEST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.EAST;
            default -> BlockFace.NORTH;
        };
        Vector v = middle.clone();
        if (width % 2 == 0) v.subtract(ccw.getDirection().multiply(0.5));
        if (height % 2 == 0) v.subtract(new Vector(0, 0.5, 0));
        return v;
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
