package io.github.apollox939.camps;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.bukkit.DyeColor;
import org.bukkit.configuration.ConfigurationSection;

/**
 * A camp's settings and where it is. Positions of single blocks are kept relative to the camp node ("dx,dy,dz"), so
 * they go wherever the camp goes.
 */
public final class Camp {
    public static final int MAX_MEMBERS = 12;
    public static final int MAX_SIZE = 4;

    /** What a wall or ceiling block of a Cube camp is, when it isn't plain base. Floors only know glass. */
    public enum Wall { GLASS, OPENING }

    /** A wall block remembered while the Cube Upgrade is out: what it was, and its own color (or null). */
    public record Art(Wall wall, DyeColor color) {}

    /** Where a player stood, to send them back there when the camp is packed up. */
    public record Spot(String world, double x, double y, double z, float yaw, float pitch) {}

    public final int id;
    public UUID owner;
    public String ownerName;
    public String name;
    public boolean open;
    public DyeColor color = DyeColor.WHITE;
    public final Map<UUID, String> members = new LinkedHashMap<>();
    /** How many Size Upgrades are in it, 0 to 4. */
    public int size;
    public boolean cube;
    public boolean showShield;
    /** The item model a packed camp shows (an item's id, like "minecraft:diamond"), or null for a lodestone. */
    public String look;

    /** Where its camp node is while it's placed; world is null when it's packed. */
    public String world;
    public int x, y, z;
    public Spot back;

    public final Set<String> floorGlass = new HashSet<>();
    /** The wall and ceiling blocks the Cube Upgrade put there (players' own blocks there are left alone). */
    public final Set<String> shell = new HashSet<>();
    /** Wall and ceiling blocks that are glass or an opening (the rest is base), for the size it has now. */
    public final Map<String, Wall> walls = new HashMap<>();
    public final Map<String, DyeColor> ownColors = new HashMap<>();
    /** What the walls had while the Cube Upgrade is out, so it comes back with it. */
    public final Map<String, Art> cubeArt = new HashMap<>();
    /** Sizes whose ring was cut off by taking a Size Upgrade out: what was in it is kept, to come back. */
    public final Set<Integer> kept = new TreeSet<>();
    /** Grass and the like right under the floor (they turn to dirt there), to put back when the camp leaves. */
    public final Map<String, String> under = new HashMap<>();

    private Camp(int id) {
        this.id = id;
    }

    public static Camp create(int id, UUID owner, String ownerName) {
        Camp c = new Camp(id);
        c.owner = owner;
        c.ownerName = ownerName;
        c.name = ownerName + "'s Camp";
        return c;
    }

    public boolean isPlaced() {
        return world != null;
    }

    public void place(String world, int x, int y, int z, Spot back) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.back = back;
    }

    public void packed() {
        world = null;
        back = null;
    }

    /** Takes on the look of another (packed) camp: its name, color, upgrades and camp blocks. */
    public void copyLayout(Camp from) {
        name = from.name;
        color = from.color;
        size = from.size;
        cube = from.cube;
        look = from.look;
        floorGlass.clear();
        floorGlass.addAll(from.floorGlass);
        shell.clear();
        shell.addAll(from.shell);
        walls.clear();
        walls.putAll(from.walls);
        ownColors.clear();
        ownColors.putAll(from.ownColors);
        cubeArt.clear();
        cubeArt.putAll(from.cubeArt);
        kept.clear();
    }

    public Box box() {
        return Box.camp(x, y, z, size);
    }

    public boolean isOwner(UUID player) {
        return owner.equals(player);
    }

    /** Owner, members, or anyone while it's open. Admins are checked elsewhere. */
    public boolean canBuild(UUID player) {
        return open || isOwner(player) || members.containsKey(player);
    }

    public static String key(int dx, int dy, int dz) {
        return dx + "," + dy + "," + dz;
    }

    public static int[] unkey(String key) {
        String[] p = key.split(",");
        return new int[] {Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])};
    }

    /** The key of a world position in this (placed) camp. */
    public String keyAt(int wx, int wy, int wz) {
        return key(wx - x, wy - y, wz - z);
    }

    public void save(ConfigurationSection s) {
        s.set("owner", owner.toString());
        s.set("owner-name", ownerName);
        s.set("name", name);
        s.set("open", open);
        s.set("color", color.name());
        ConfigurationSection m = s.createSection("members");
        members.forEach((uuid, n) -> m.set(uuid.toString(), n));
        s.set("size", size);
        s.set("cube", cube);
        s.set("show-shield", showShield);
        s.set("look", look);
        if (isPlaced()) {
            s.set("placed.world", world);
            s.set("placed.x", x);
            s.set("placed.y", y);
            s.set("placed.z", z);
            if (back != null) {
                s.set("placed.back.world", back.world());
                s.set("placed.back.x", back.x());
                s.set("placed.back.y", back.y());
                s.set("placed.back.z", back.z());
                s.set("placed.back.yaw", (double) back.yaw());
                s.set("placed.back.pitch", (double) back.pitch());
            }
        }
        s.set("floor-glass", new java.util.ArrayList<>(new TreeSet<>(floorGlass)));
        s.set("shell", new java.util.ArrayList<>(new TreeSet<>(shell)));
        ConfigurationSection w = s.createSection("walls");
        walls.forEach((k, v) -> w.set(k, v.name()));
        ConfigurationSection o = s.createSection("own-colors");
        ownColors.forEach((k, v) -> o.set(k, v.name()));
        ConfigurationSection a = s.createSection("cube-art");
        // "GLASS", "OPENING BLUE", "BASE RED" (base is only remembered for its own color)
        cubeArt.forEach((k, v) -> a.set(k, (v.wall() == null ? "BASE" : v.wall().name())
                + (v.color() == null ? "" : " " + v.color().name())));
        s.set("kept", new java.util.ArrayList<>(kept));
        ConfigurationSection u = s.createSection("under");
        under.forEach(u::set);
    }

    public static Camp load(int id, ConfigurationSection s) {
        Camp c = new Camp(id);
        c.owner = UUID.fromString(s.getString("owner"));
        c.ownerName = s.getString("owner-name", "?");
        c.name = s.getString("name", c.ownerName + "'s Camp");
        c.open = s.getBoolean("open");
        c.color = DyeColor.valueOf(s.getString("color", "WHITE"));
        ConfigurationSection m = s.getConfigurationSection("members");
        if (m != null) {
            for (String k : m.getKeys(false)) c.members.put(UUID.fromString(k), m.getString(k));
        }
        c.size = s.getInt("size");
        c.cube = s.getBoolean("cube");
        c.showShield = s.getBoolean("show-shield");
        c.look = s.getString("look");
        if (s.isString("placed.world")) {
            Spot back = null;
            if (s.isString("placed.back.world")) {
                back = new Spot(s.getString("placed.back.world"), s.getDouble("placed.back.x"),
                        s.getDouble("placed.back.y"), s.getDouble("placed.back.z"),
                        (float) s.getDouble("placed.back.yaw"), (float) s.getDouble("placed.back.pitch"));
            }
            c.place(s.getString("placed.world"), s.getInt("placed.x"), s.getInt("placed.y"), s.getInt("placed.z"),
                    back);
        }
        c.floorGlass.addAll(s.getStringList("floor-glass"));
        c.shell.addAll(s.getStringList("shell"));
        ConfigurationSection w = s.getConfigurationSection("walls");
        if (w != null) {
            for (String k : w.getKeys(false)) c.walls.put(k, Wall.valueOf(w.getString(k)));
        }
        ConfigurationSection o = s.getConfigurationSection("own-colors");
        if (o != null) {
            for (String k : o.getKeys(false)) c.ownColors.put(k, DyeColor.valueOf(o.getString(k)));
        }
        ConfigurationSection a = s.getConfigurationSection("cube-art");
        if (a != null) {
            for (String k : a.getKeys(false)) {
                String[] v = a.getString(k).split(" ");
                Wall wall = v[0].equals("BASE") ? null : Wall.valueOf(v[0]);
                c.cubeArt.put(k, new Art(wall, v.length > 1 ? DyeColor.valueOf(v[1]) : null));
            }
        }
        c.kept.addAll(s.getIntegerList("kept"));
        ConfigurationSection u = s.getConfigurationSection("under");
        if (u != null) {
            for (String k : u.getKeys(false)) c.under.put(k, u.getString(k));
        }
        return c;
    }
}
