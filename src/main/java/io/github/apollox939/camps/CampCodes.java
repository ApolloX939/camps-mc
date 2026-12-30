package io.github.apollox939.camps;

import java.io.File;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.structure.Palette;
import org.bukkit.structure.Structure;

/**
 * Camp codes from the Camp Data Tool. A code is short (chat can't hold a whole camp): the camp it names is kept on
 * the server, in plugins/Camps/codes/, as &lt;code&gt;.yml (its settings) and &lt;code&gt;.nbt (its blocks).
 */
public final class CampCodes {
    static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";   // no 0/O or 1/I
    private static final SecureRandom RANDOM = new SecureRandom();

    private final File dir;
    private final CampStore store;

    public CampCodes(File dir, CampStore store) {
        this.dir = dir;
        this.store = store;
    }

    static String normalize(String code) {
        return code.trim().toUpperCase().replace("-", "").replace(" ", "");
    }

    static String pretty(String code) {
        return code.substring(0, 4) + "-" + code.substring(4);
    }

    static boolean wellFormed(String code) {
        if (code.length() != 8) return false;
        for (char ch : code.toCharArray()) if (LETTERS.indexOf(ch) < 0) return false;
        return true;
    }

    private String newCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append(LETTERS.charAt(RANDOM.nextInt(LETTERS.length())));
            code = sb.toString();
        } while (new File(dir, code + ".yml").exists());
        return code;
    }

    /** A code for a packed camp (as it is now). */
    public String copy(Camp c) throws IOException {
        dir.mkdirs();
        String code = newCode();
        Region.copy(store.folder(c), "base", dir, code);
        YamlConfiguration yml = new YamlConfiguration();
        c.save(yml);
        yml.set("placed", null);
        yml.set("members", null);
        yml.set("kept", null);
        yml.set("from-camp", c.id);
        yml.save(new File(dir, code + ".yml"));
        return code;
    }

    public boolean exists(String code) {
        return wellFormed(code) && new File(dir, code + ".yml").exists() && Region.exists(dir, code);
    }

    /** A new packed camp for the player, made from a code (null if there's no such code). */
    public Camp paste(String code, UUID owner, String ownerName) throws IOException {
        if (!exists(code)) return null;
        Camp from = Camp.load(0, YamlConfiguration.loadConfiguration(new File(dir, code + ".yml")));
        Camp c = store.create(owner, ownerName);
        c.copyLayout(from);
        Region.copy(dir, code, store.folder(c), "base");
        store.save(c);
        return c;
    }

    /** How many of each block a camp's blocks (or a code's) have, most first. */
    public static Map<Material, Integer> materials(File folder, String name) throws IOException {
        Structure s = Bukkit.getStructureManager().loadStructure(new File(folder, name + ".nbt"));
        Map<Material, Integer> count = new TreeMap<>();
        for (Palette p : s.getPalettes()) {
            for (BlockState b : p.getBlocks()) {
                if (!b.getType().isAir()) count.merge(b.getType(), 1, Integer::sum);
            }
            break;                                       // one palette is the whole camp
        }
        return count;
    }

    private static final String[] PARTS = {".yml", ".nbt", ".entities.yml"};

    /** A code as one file (a zip of its settings and blocks), to take to another server. */
    public void export(String code, File out) throws IOException {
        out.getParentFile().mkdirs();
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(
                java.nio.file.Files.newOutputStream(out.toPath()))) {
            for (String ext : PARTS) {
                File f = new File(dir, code + ext);
                if (!f.exists()) continue;
                zip.putNextEntry(new java.util.zip.ZipEntry("camp" + ext));
                java.nio.file.Files.copy(f.toPath(), zip);
                zip.closeEntry();
            }
        }
    }

    /** An exported file as a new code here. */
    public String importFile(File in) throws IOException {
        dir.mkdirs();
        String code = newCode();
        boolean yml = false, nbt = false;
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(
                java.nio.file.Files.newInputStream(in.toPath()))) {
            for (java.util.zip.ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                for (String ext : PARTS) {
                    if (!e.getName().equals("camp" + ext)) continue;
                    java.nio.file.Files.copy(zip, new File(dir, code + ext).toPath());
                    yml |= ext.equals(".yml");
                    nbt |= ext.equals(".nbt");
                }
            }
        }
        String bad = !yml || !nbt ? "it isn't an exported camp" : null;
        if (bad == null) {
            try {
                Camp.load(0, YamlConfiguration.loadConfiguration(new File(dir, code + ".yml")));
            } catch (RuntimeException e) {
                bad = "its settings can't be read (" + e.getMessage() + ")";
            }
        }
        if (bad != null) {
            for (String ext : PARTS) new File(dir, code + ext).delete();
            throw new IOException(bad);
        }
        return code;
    }

    public File dir() {
        return dir;
    }
}
