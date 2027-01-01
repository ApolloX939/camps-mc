package io.github.apollox939.camps;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** The camp items: a camp (empty or holding a packed camp), its parts, the upgrades and the Camp Data Tool. */
public final class CampItems {
    public enum Kind {
        FRAME(Material.IRON_BARS, "Camp Frame", "The structure a camp is built on"),
        CORE(Material.HEART_OF_THE_SEA, "Spatial Core", "Folds a camp's space so it fits in your pocket"),
        EMITTER(Material.END_ROD, "Air Shield Emitter", "Keeps liquids out of a camp"),
        ANCHOR(Material.CRYING_OBSIDIAN, "Dimensional Anchor", "Keeps a camp's space in place when it's set down"),
        CAMP(Material.LODESTONE, "Camp", "Place it to set up a camp; sneak-punch its camp node to pack it up"),
        SIZE(Material.AMETHYST_SHARD, "Camp Size Upgrade", "Grows a camp by 3 on each side (up to 4)"),
        /** Gone: it does nothing, but is still known so a leftover one can't be used as a shulker shell. */
        CUBE(Material.SHULKER_SHELL, "Camp Cube Upgrade", "No longer used"),
        TOOL(Material.RECOVERY_COMPASS, "Camp Data Tool", "Copy a camp as a code, or paste one into an empty camp");

        public final Material material;
        public final String title;
        public final String about;

        Kind(Material material, String title, String about) {
            this.material = material;
            this.title = title;
            this.about = about;
        }

        public String id() {
            return name().toLowerCase();
        }

        /** The camp item with this ID, or null. */
        public static Kind byId(String id) {
            try {
                return valueOf(id.toUpperCase());
            } catch (IllegalArgumentException e) {
                return null;
            }
        }

        /** The camp items there are to get. */
        public static List<Kind> given() {
            return Arrays.stream(values()).filter(k -> k != CUBE).toList();
        }
    }

    private final Plugin plugin;
    private final NamespacedKey kindKey;
    private final NamespacedKey idKey;

    public CampItems(Plugin plugin) {
        this.plugin = plugin;
        kindKey = new NamespacedKey(plugin, "item");
        idKey = new NamespacedKey(plugin, "camp_id");
    }

    public ItemStack make(Kind kind, int amount) {
        ItemStack item = new ItemStack(kind.material, amount);
        item.editMeta(meta -> {
            meta.displayName(Component.text(kind.title, NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Component.text(kind.about, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
            meta.setEnchantmentGlintOverride(true);
            meta.getPersistentDataContainer().set(kindKey, PersistentDataType.STRING, kind.id());
        });
        return item;
    }

    /** The camp item of a packed camp. */
    public ItemStack camp(Camp c) {
        ItemStack item = make(Kind.CAMP, 1);
        item.editMeta(meta -> {
            meta.displayName(Component.text(c.name, NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            int w = Box.camp(0, 0, 0, c.size).sizeX();
            lore.add(gray("Camp " + c.id + " of " + c.ownerName));
            lore.add(gray(w + "x" + w));
            lore.add(gray("Place it to set it up again"));
            meta.lore(lore);
            meta.getPersistentDataContainer().set(idKey, PersistentDataType.INTEGER, c.id);
            meta.setMaxStackSize(1);
            NamespacedKey look = c.look == null ? null : NamespacedKey.fromString(c.look);
            if (look != null) meta.setItemModel(look);      // still a lodestone, it only looks like the item
        });
        return item;
    }

    private static Component gray(String s) {
        return Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }

    /** The look of an item for a packed camp: its own item model if it has one, else its item's. */
    public static String lookOf(ItemStack item) {
        if (item.hasItemMeta() && item.getItemMeta().hasItemModel()) return item.getItemMeta().getItemModel().toString();
        return item.getType().getKey().toString();
    }

    /** What camp item this is, or null for any other item. */
    public Kind kind(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String k = item.getItemMeta().getPersistentDataContainer().get(kindKey, PersistentDataType.STRING);
        return k == null ? null : Kind.byId(k);
    }

    public boolean is(ItemStack item, Kind kind) {
        return kind(item) == kind;
    }

    /** The camp ID a camp item holds, or 0 for an empty camp. */
    public int campId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0;
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        Integer id = pdc.get(idKey, PersistentDataType.INTEGER);
        return id == null ? 0 : id;
    }

    /** The recipes, from Mineclonia's materials (as in the mod). */
    public List<NamespacedKey> addRecipes() {
        List<NamespacedKey> keys = new ArrayList<>();
        RecipeChoice frame = new RecipeChoice.ExactChoice(make(Kind.FRAME, 1));
        RecipeChoice core = new RecipeChoice.ExactChoice(make(Kind.CORE, 1));
        RecipeChoice emitter = new RecipeChoice.ExactChoice(make(Kind.EMITTER, 1));
        RecipeChoice anchor = new RecipeChoice.ExactChoice(make(Kind.ANCHOR, 1));
        keys.add(shaped(Kind.FRAME, 2, new String[] {"I I", " I ", "I I"}, 'I', Material.IRON_INGOT));
        keys.add(shaped(Kind.CORE, 1, new String[] {"GDG", "DRD", "GDG"}, 'G', Material.GOLD_INGOT, 'D',
                Material.DIAMOND, 'R', Material.REDSTONE));
        keys.add(shaped(Kind.EMITTER, 1, new String[] {"SSS", "IRI", "III"}, 'S', Material.GLASS, 'I',
                Material.IRON_INGOT, 'R', Material.REDSTONE));
        keys.add(shaped(Kind.ANCHOR, 1, new String[] {"OEO", "OFO", "OEO"}, 'O', Material.OBSIDIAN, 'E',
                Material.ENDER_EYE, 'F', frame));
        keys.add(shaped(Kind.CAMP, 1, new String[] {"FEF", "FCF", "FAF"}, 'F', frame, 'E', emitter, 'C', core, 'A',
                anchor));
        keys.add(shaped(Kind.SIZE, 1, new String[] {" F ", "FCF", " F "}, 'F', frame, 'C', core));
        return keys;
    }

    private NamespacedKey shaped(Kind kind, int amount, String[] shape, Object... ingredients) {
        NamespacedKey key = new NamespacedKey(plugin, kind.id());
        ShapedRecipe r = new ShapedRecipe(key, make(kind, amount));
        r.shape(shape);
        for (int i = 0; i < ingredients.length; i += 2) {
            char c = (Character) ingredients[i];
            Object o = ingredients[i + 1];
            if (o instanceof Material m) r.setIngredient(c, m);
            else r.setIngredient(c, (RecipeChoice) o);
        }
        Bukkit.removeRecipe(key);
        Bukkit.addRecipe(r);
        return key;
    }
}
