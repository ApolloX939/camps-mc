package io.github.apollox939.camps;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Every camp, in plugins/Camps/camps/: one &lt;id&gt;.yml each for its settings, and a folder &lt;id&gt;/ for what it
 * holds (its base while it's packed, the land under it while it's placed, rings cut off by taking out Size Upgrades).
 */
public final class CampStore {
    private final File dir;
    private final Logger log;
    private final Map<Integer, Camp> camps = new TreeMap<>();
    private int nextId = 1;

    public CampStore(File dir, Logger log) {
        this.dir = dir;
        this.log = log;
    }

    public void load() {
        dir.mkdirs();
        camps.clear();
        File[] files = dir.listFiles((d, n) -> n.matches("\\d+\\.yml"));
        if (files != null) {
            for (File f : files) {
                int id = Integer.parseInt(f.getName().replace(".yml", ""));
                try {
                    camps.put(id, Camp.load(id, YamlConfiguration.loadConfiguration(f)));
                } catch (RuntimeException e) {
                    log.severe("Couldn't read camp " + f + ": " + e);
                }
            }
        }
        File next = new File(dir, "next-id.txt");
        try {
            if (next.exists()) nextId = Integer.parseInt(Files.readString(next.toPath()).trim());
        } catch (IOException | NumberFormatException e) {
            log.warning("Couldn't read " + next + ": " + e);
        }
        for (int id : camps.keySet()) nextId = Math.max(nextId, id + 1);
    }

    public Camp get(int id) {
        return camps.get(id);
    }

    public Collection<Camp> all() {
        return Collections.unmodifiableCollection(camps.values());
    }

    /** A new camp with the next free ID (IDs are never used twice). */
    public Camp create(UUID owner, String ownerName) {
        Camp c = Camp.create(nextId++, owner, ownerName);
        camps.put(c.id, c);
        try {
            Files.writeString(new File(dir, "next-id.txt").toPath(), Integer.toString(nextId));
        } catch (IOException e) {
            log.severe("Couldn't save the next camp ID: " + e);
        }
        save(c);
        return c;
    }

    public void save(Camp c) {
        YamlConfiguration yml = new YamlConfiguration();
        c.save(yml);
        File f = new File(dir, c.id + ".yml");
        File tmp = new File(dir, c.id + ".yml.tmp");
        try {
            yml.save(tmp);
            Files.move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            log.severe("Couldn't save camp " + c.id + ": " + e);
        }
    }

    /** The folder with what the camp holds. */
    public File folder(Camp c) {
        File f = new File(dir, Integer.toString(c.id));
        f.mkdirs();
        return f;
    }

    /** The placed camp whose box has this block, or null. */
    public Camp at(String world, int x, int y, int z) {
        for (Camp c : camps.values()) {
            if (world.equals(c.world) && c.box().contains(x, y, z)) return c;
        }
        return null;
    }

    public List<Camp> placedIn(String world) {
        List<Camp> out = new ArrayList<>();
        for (Camp c : camps.values()) {
            if (world.equals(c.world)) out.add(c);
        }
        return out;
    }

    public List<Camp> placed() {
        List<Camp> out = new ArrayList<>();
        for (Camp c : camps.values()) {
            if (c.isPlaced()) out.add(c);
        }
        return out;
    }
}
