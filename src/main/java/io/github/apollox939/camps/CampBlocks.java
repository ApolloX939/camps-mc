package io.github.apollox939.camps;

import org.bukkit.DyeColor;
import org.bukkit.Material;

/**
 * The blocks a camp is made of: base is concrete and glass is stained glass, in the camp's color or a block's own.
 * The camp node is a lodestone.
 */
public final class CampBlocks {
    public static final Material NODE = Material.LODESTONE;

    private CampBlocks() {}

    /** The block for base or glass in a color. */
    public static Material material(boolean glass, DyeColor color) {
        return Material.valueOf(color.name() + (glass ? "_STAINED_GLASS" : "_CONCRETE"));
    }

    /** Base or glass of any color. */
    public static boolean isShell(Material m) {
        return color(m) != null;
    }

    /** The color of a base or glass block, or null for any other block. */
    public static DyeColor color(Material m) {
        String n = m.name();
        String prefix;
        if (n.endsWith("_STAINED_GLASS")) prefix = n.substring(0, n.length() - "_STAINED_GLASS".length());
        else if (n.endsWith("_CONCRETE")) prefix = n.substring(0, n.length() - "_CONCRETE".length());
        else return null;
        try {
            return DyeColor.valueOf(prefix);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Whether a camp block is glass (else it's base). */
    public static boolean isGlass(Material m) {
        return m.name().endsWith("_STAINED_GLASS");
    }

    /** The color of a dye item, or null. */
    public static DyeColor dye(Material m) {
        String n = m.name();
        if (!n.endsWith("_DYE")) return null;
        try {
            return DyeColor.valueOf(n.substring(0, n.length() - 4));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
