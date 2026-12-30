package io.github.apollox939.camps;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Placing, packing and resizing camps, their Cube walls and their colors.
 *
 * <p>A placed camp keeps the land it replaced in its folder, in shells: "land-0" is the box of a camp without Size
 * Upgrades, "land-&lt;n&gt;-&lt;i&gt;" the parts of the ring the n-th Size Upgrade added. Packing it puts them back
 * and keeps the camp as "base". Taking a Size Upgrade out keeps the cut-off ring as "kept-&lt;n&gt;-&lt;i&gt;", which
 * comes back when it grows again.
 */
public final class CampService {
    private final CampsPlugin plugin;
    private final CampStore store;
    private final CampItems items;
    private final BuildCheck build;

    public CampService(CampsPlugin plugin, CampStore store, CampItems items, BuildCheck build) {
        this.plugin = plugin;
        this.store = store;
        this.items = items;
        this.build = build;
    }

    /** The parts of the n-th shell of a camp with its node at x, y, z. */
    static List<Box> shell(int x, int y, int z, int n) {
        if (n == 0) return List.of(Box.camp(x, y, z, 0));
        return Box.camp(x, y, z, n).minus(Box.camp(x, y, z, n - 1));
    }

    static String land(int n, int i) {
        return n == 0 ? "land-0" : "land-" + n + "-" + i;
    }

    static String kept(int n, int i) {
        return "kept-" + n + "-" + i;
    }

    /** Why a camp of this size can't be at x, y, z (null if it can). self: the camp being resized, else null. */
    public String whyNot(Player p, World w, int x, int y, int z, int size, Camp self) {
        if (plugin.disabledWorlds().contains(w.getName())) return "camps can't be placed in this world";
        Box box = Box.camp(x, y, z, size);
        if (box.minY() < w.getMinHeight() || box.maxY() >= w.getMaxHeight()) return "there isn't room up to the sky";
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                if (!w.isChunkGenerated(cx, cz)) return "the land isn't generated yet";
            }
        }
        for (Camp o : store.placedIn(w.getName())) {
            if (o != self && o.box().grow(plugin.gap()).intersects(box)) return "another camp is too close";
        }
        if (p != null && !p.hasPermission(CampsPlugin.ADMIN)) {
            String why = build.deny(p, w, box);       // the whole box: a camp is protected all the way up
            if (why != null) return why;
        }
        return null;
    }

    /**
     * Sets up the camp in a camp item at the block, for the player (who is moved into it). Returns null when it's
     * placed, else why not (then nothing changed).
     */
    public String place(Player p, ItemStack item, Block at) {
        int id = items.campId(item);
        Camp c = id == 0 ? null : store.get(id);
        if (id != 0 && c == null) return "this camp's data is missing (camp " + id + ")";
        if (c != null && c.isPlaced()) return "this camp is already set up somewhere";
        World w = at.getWorld();
        int x = at.getX(), y = at.getY(), z = at.getZ();
        String why = whyNot(p, w, x, y, z, c == null ? 0 : c.size, null);
        if (why != null) return why;
        if (c == null) c = store.create(p.getUniqueId(), p.getName());
        File folder = store.folder(c);
        Box box = Box.camp(x, y, z, c.size);
        try {
            for (int n = 0; n <= c.size; n++) {
                List<Box> parts = shell(x, y, z, n);
                for (int i = 0; i < parts.size(); i++) Region.save(w, parts.get(i), folder, land(n, i));
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Couldn't save the land under camp " + c.id, e);
            return "the land here couldn't be saved";
        }
        Location from = p.getLocation();
        List<Player> inside = playersIn(w, box);
        c.under.clear();
        Region.clear(w, box);
        c.place(w.getName(), x, y, z, new Camp.Spot(w.getName(), from.getX(), from.getY(), from.getZ(),
                from.getYaw(), from.getPitch()));
        try {
            if (Region.exists(folder, "base")) {
                Region.place(w, box, folder, "base");
                Region.delete(folder, "base");
            } else {
                floor(c, w, box);
                if (c.cube) buildWalls(c, w);
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Couldn't unpack camp " + c.id, e);
        }
        w.getBlockAt(x, y, z).setType(CampBlocks.NODE, false);
        rememberUnder(c, w, box);
        store.save(c);
        inside.add(p);
        Location arrive = new Location(w, x + 0.5, y + 1, z + 2.5, 180f, 0f);
        for (Player o : inside) o.teleport(arrive);
        plugin.getLogger().info("Camp " + c.id + " placed by " + p.getName() + " at " + w.getName() + " " + x + ","
                + y + "," + z);
        return null;
    }

    /**
     * Packs up a placed camp and puts the land back. The camp item goes to `to` (dropped at their feet if their
     * inventory is full), and `by`, if they're in the camp, goes back to where they were when they placed it.
     */
    public String pack(Camp c, Player by, Player to) {
        World w = Bukkit.getWorld(c.world);
        if (w == null) return "the camp's world isn't loaded";
        Box box = c.box();
        File folder = store.folder(c);
        try {
            Region.save(w, box, folder, "base");
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Couldn't pack camp " + c.id, e);
            return "the camp couldn't be saved";
        }
        List<Player> inside = playersIn(w, box);
        Region.clear(w, box);
        try {
            for (int n = 0; n <= c.size; n++) {
                List<Box> parts = shell(c.x, c.y, c.z, n);
                for (int i = 0; i < parts.size(); i++) {
                    if (Region.exists(folder, land(n, i))) {
                        Region.place(w, parts.get(i), folder, land(n, i));
                        Region.delete(folder, land(n, i));
                    }
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Couldn't put the land back under camp " + c.id, e);
        }
        restoreUnder(c, w, box);
        Camp.Spot back = c.back;
        c.packed();
        store.save(c);
        plugin.visuals().forget(c);
        for (Player o : inside) {
            if (o == by && back != null && Bukkit.getWorld(back.world()) != null) {
                o.teleport(new Location(Bukkit.getWorld(back.world()), back.x(), back.y(), back.z(), back.yaw(),
                        back.pitch()));
            } else {
                Location l = o.getLocation();
                o.teleport(w.getHighestBlockAt(l).getLocation().add(0.5, 1, 0.5));
            }
        }
        if (to != null) give(to, items.camp(c));
        plugin.getLogger().info("Camp " + c.id + " packed" + (by == null ? "" : " by " + by.getName()));
        return null;
    }

    public static void give(Player p, ItemStack item) {
        for (ItemStack left : p.getInventory().addItem(item).values()) p.getWorld().dropItem(p.getLocation(), left);
    }

    /** Grows or shrinks a placed camp one Size Upgrade at a time. Returns null when done, else why not. */
    public String resize(Camp c, int to, Player by) {
        World w = Bukkit.getWorld(c.world);
        if (w == null) return "the camp's world isn't loaded";
        to = Math.max(0, Math.min(Camp.MAX_SIZE, to));
        while (c.size != to) {
            String why = c.size < to ? grow(c, w, by) : shrink(c, w);
            if (why != null) return why;
        }
        return null;
    }

    private String grow(Camp c, World w, Player by) {
        int n = c.size + 1;
        String why = whyNot(by, w, c.x, c.y, c.z, n, c);
        if (why != null) return "there isn't room: " + why;
        File folder = store.folder(c);
        List<Box> parts = shell(c.x, c.y, c.z, n);
        try {
            for (int i = 0; i < parts.size(); i++) Region.save(w, parts.get(i), folder, land(n, i));
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Couldn't save the land around camp " + c.id, e);
            return "the land around it couldn't be saved";
        }
        if (c.cube) stripWalls(c, w);
        Box box = Box.camp(c.x, c.y, c.z, n);
        boolean wasKept = c.kept.remove(n);
        for (int i = 0; i < parts.size(); i++) {
            Box part = parts.get(i);
            Region.clear(w, part);
            try {
                if (wasKept && Region.exists(folder, kept(n, i))) {
                    Region.place(w, part, folder, kept(n, i));
                    Region.delete(folder, kept(n, i));
                } else if (part.minY() == box.minY()) {
                    floor(c, w, new Box(part.minX(), part.minY(), part.minZ(), part.maxX(), part.minY(), part.maxZ()));
                }
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Couldn't bring back the ring of camp " + c.id, e);
            }
        }
        c.size = n;
        for (Box part : parts) rememberUnder(c, w, part);
        if (c.cube) buildWalls(c, w);
        store.save(c);
        return null;
    }

    private String shrink(Camp c, World w) {
        int n = c.size;
        File folder = store.folder(c);
        if (c.cube) stripWalls(c, w);
        List<Box> parts = shell(c.x, c.y, c.z, n);
        Box inner = Box.camp(c.x, c.y, c.z, n - 1);
        try {
            for (int i = 0; i < parts.size(); i++) Region.save(w, parts.get(i), folder, kept(n, i));
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Couldn't keep the ring of camp " + c.id, e);
            if (c.cube) buildWalls(c, w);
            return "the cut-off ring couldn't be kept";
        }
        Location safe = new Location(w, c.x + 0.5, c.y + 1, c.z + 2.5);
        for (Box part : parts) {
            for (Player o : playersIn(w, part)) o.teleport(safe);
        }
        for (int i = 0; i < parts.size(); i++) {
            Region.clear(w, parts.get(i));
            try {
                if (Region.exists(folder, land(n, i))) {
                    Region.place(w, parts.get(i), folder, land(n, i));
                    Region.delete(folder, land(n, i));
                }
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Couldn't put the land back around camp " + c.id, e);
            }
        }
        for (Box part : parts) restoreUnder(c, w, part);
        c.kept.add(n);
        c.size = n - 1;
        if (c.cube) buildWalls(c, w);
        store.save(c);
        return null;
    }

    /** Puts the Cube Upgrade in (walls and ceiling) or takes it out. */
    public void setCube(Camp c, boolean on) {
        World w = Bukkit.getWorld(c.world);
        if (w == null || c.cube == on) return;
        if (on) {
            c.cube = true;
            buildWalls(c, w);
        } else {
            stripWalls(c, w);
            c.cube = false;
        }
        store.save(c);
    }

    /** The camp floor in a box's bottom layer, and the camp node if it's in it. */
    void floor(Camp c, World w, Box b) {
        int y = b.minY();
        for (int x = b.minX(); x <= b.maxX(); x++) {
            for (int z = b.minZ(); z <= b.maxZ(); z++) {
                String k = c.keyAt(x, y, z);
                Material m = CampBlocks.material(c.floorGlass.contains(k) ? Camp.Wall.GLASS : null, colorAt(c, k));
                w.getBlockAt(x, y, z).setType(m, false);
            }
        }
        if (b.contains(c.x, c.y, c.z)) w.getBlockAt(c.x, c.y, c.z).setType(CampBlocks.NODE, false);
    }

    private DyeColor colorAt(Camp c, String key) {
        DyeColor own = plugin.individualColors() ? c.ownColors.get(key) : null;
        return own != null ? own : c.color;
    }

    /**
     * A Cube camp's walls and ceiling: camp base in every empty spot (blocks players put there stay). What the walls
     * had when the Cube Upgrade was taken out comes back where it's wall again.
     */
    void buildWalls(Camp c, World w) {
        Box box = c.box();
        for (Map.Entry<String, Camp.Art> e : c.cubeArt.entrySet()) {
            int[] d = Camp.unkey(e.getKey());
            if (!box.isWall(c.x + d[0], c.y + d[1], c.z + d[2])) continue;
            if (e.getValue().wall() != null) c.walls.put(e.getKey(), e.getValue().wall());
            if (e.getValue().color() != null) c.ownColors.put(e.getKey(), e.getValue().color());
        }
        c.cubeArt.clear();
        forWalls(box, (x, y, z) -> {
            Block b = w.getBlockAt(x, y, z);
            if (!(b.getType().isAir() || b.isLiquid() || b.isReplaceable())) return;
            String k = c.keyAt(x, y, z);
            c.shell.add(k);
            b.setType(CampBlocks.material(c.walls.get(k), colorAt(c, k)), false);
        });
    }

    /** Takes a Cube camp's walls and ceiling away, remembering their glass, openings and own colors. */
    void stripWalls(Camp c, World w) {
        Box box = c.box();
        forWalls(box, (x, y, z) -> {
            String k = c.keyAt(x, y, z);
            if (!c.shell.contains(k)) return;
            Block b = w.getBlockAt(x, y, z);
            Camp.Wall wall = c.walls.get(k);
            boolean ours = wall == Camp.Wall.OPENING ? b.getType().isAir() : CampBlocks.isShell(b.getType());
            if (ours) {
                DyeColor own = c.ownColors.get(k);
                if (wall != null || own != null) c.cubeArt.put(k, new Camp.Art(wall, own));
                b.setType(Material.AIR, false);
            }
            c.shell.remove(k);
            c.walls.remove(k);
            c.ownColors.remove(k);
        });
    }

    /** Blocks that turn to dirt under a block and are worth putting back. */
    static boolean spreads(Material m) {
        return m == Material.GRASS_BLOCK || m == Material.MYCELIUM || m == Material.PODZOL
                || m == Material.DIRT_PATH || m == Material.FARMLAND;
    }

    /** Remembers the grass (and the like) right under the floor of the camp's part b, if b reaches the floor. */
    void rememberUnder(Camp c, World w, Box b) {
        if (b.minY() != c.y) return;
        int y = c.y - 1;
        if (y < w.getMinHeight()) return;
        for (int x = b.minX(); x <= b.maxX(); x++) {
            for (int z = b.minZ(); z <= b.maxZ(); z++) {
                Block under = w.getBlockAt(x, y, z);
                if (spreads(under.getType())) c.under.put(c.keyAt(x, y, z), under.getBlockData().getAsString());
            }
        }
    }

    /** Puts back what turned to dirt under the floor of part b. */
    void restoreUnder(Camp c, World w, Box b) {
        if (b.minY() != c.y) return;
        int y = c.y - 1;
        for (int x = b.minX(); x <= b.maxX(); x++) {
            for (int z = b.minZ(); z <= b.maxZ(); z++) {
                String data = c.under.remove(c.keyAt(x, y, z));
                if (data == null) continue;
                Block under = w.getBlockAt(x, y, z);
                if (under.getType() != Material.DIRT) continue;     // dug or changed since: leave it
                try {
                    under.setBlockData(Bukkit.createBlockData(data), false);
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Couldn't put back " + data + " under camp " + c.id);
                }
            }
        }
    }

    interface Cell {
        void at(int x, int y, int z);
    }

    static void forWalls(Box box, Cell cell) {
        for (int y = box.minY() + 1; y <= box.maxY(); y++) {
            for (int x = box.minX(); x <= box.maxX(); x++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    if (box.isWall(x, y, z)) cell.at(x, y, z);
                }
            }
        }
    }

    /** The camp's own blocks: its node, its floor, and the walls the Cube Upgrade made. */
    public boolean isCampBlock(Camp c, Block b) {
        int x = b.getX(), y = b.getY(), z = b.getZ();
        if (x == c.x && y == c.y && z == c.z) return true;
        Box box = c.box();
        if (box.isFloor(x, y, z)) return CampBlocks.isShell(b.getType());
        return box.isWall(x, y, z) && c.shell.contains(c.keyAt(x, y, z)) && CampBlocks.isShell(b.getType());
    }

    /** Recolors the camp: every camp block (all) or only those without a color of their own. */
    public void recolor(Camp c, DyeColor color, boolean all) {
        c.color = color;
        if (all) c.ownColors.clear();
        World w = c.isPlaced() ? Bukkit.getWorld(c.world) : null;
        if (w != null) repaint(c, w);
        store.save(c);
    }

    /** Puts every floor and wall block back in its color. */
    void repaint(Camp c, World w) {
        Box box = c.box();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                Block b = w.getBlockAt(x, box.minY(), z);
                if (CampBlocks.isShell(b.getType())) paint(c, b);
            }
        }
        forWalls(box, (x, y, z) -> {
            Block b = w.getBlockAt(x, y, z);
            if (c.shell.contains(c.keyAt(x, y, z)) && CampBlocks.isShell(b.getType())) paint(c, b);
        });
    }

    /** A camp block in its color (its own, or the camp's), keeping it base or glass. */
    public void paint(Camp c, Block b) {
        String k = c.keyAt(b.getX(), b.getY(), b.getZ());
        b.setType(CampBlocks.material(CampBlocks.wall(b.getType()), colorAt(c, k)), false);
    }

    /** Sneak-punch: floor base and glass swap; walls go base, glass, opening, base. */
    public void cycle(Camp c, Block b) {
        String k = c.keyAt(b.getX(), b.getY(), b.getZ());
        if (c.box().isFloor(b.getX(), b.getY(), b.getZ())) {
            if (!c.floorGlass.remove(k)) c.floorGlass.add(k);
            b.setType(CampBlocks.material(c.floorGlass.contains(k) ? Camp.Wall.GLASS : null, colorAt(c, k)), false);
        } else {
            Camp.Wall next = CampBlocks.nextWall(c.walls.get(k));
            if (next == null) c.walls.remove(k);
            else c.walls.put(k, next);
            b.setType(CampBlocks.material(next, colorAt(c, k)), false);
        }
        store.save(c);
    }

    /** A block with its own color (or null: back to the camp's). */
    public void colorBlock(Camp c, Block b, DyeColor color) {
        String k = c.keyAt(b.getX(), b.getY(), b.getZ());
        if (color == null) c.ownColors.remove(k);
        else c.ownColors.put(k, color);
        paint(c, b);
        store.save(c);
    }

    /** Puts a missing camp node back. */
    public void repairNode(Camp c) {
        World w = Bukkit.getWorld(c.world);
        if (w != null) w.getBlockAt(c.x, c.y, c.z).setType(CampBlocks.NODE, false);
    }

    public boolean hasNode(Camp c) {
        World w = Bukkit.getWorld(c.world);
        return w != null && w.getBlockAt(c.x, c.y, c.z).getType() == CampBlocks.NODE;
    }

    static List<Player> playersIn(World w, Box b) {
        List<Player> out = new ArrayList<>();
        for (Player p : w.getPlayers()) {
            Location l = p.getLocation();
            if (b.contains(l.getBlockX(), l.getBlockY(), l.getBlockZ())) out.add(p);
        }
        return out;
    }
}
