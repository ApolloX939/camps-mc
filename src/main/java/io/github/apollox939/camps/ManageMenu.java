package io.github.apollox939.camps;

import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

/**
 * A camp's management window (right-click its camp node): name, open to anyone, members, color, showing the air
 * shield, and its upgrade slots (4 Size Upgrades, 1 Cube Upgrade).
 */
public final class ManageMenu extends Menu {
    static final int[] SIZE_SLOTS = {19, 20, 21, 22};
    static final int CUBE_SLOT = 25;
    static final int LOOK_SLOT = 6;

    private final CampsPlugin plugin;
    private final Camp c;

    public ManageMenu(CampsPlugin plugin, Player viewer, Camp c) {
        super(viewer, 4, c.name);
        this.plugin = plugin;
        this.c = c;
    }

    @Override
    protected void draw() {
        int w = Box.camp(0, 0, 0, c.size).sizeX();
        inv.setItem(0, button(Material.NAME_TAG, "Name: " + c.name, "Click to rename"));
        inv.setItem(1, button(c.open ? Material.OAK_DOOR : Material.IRON_DOOR, c.open ? "Open to anyone" : "Members only",
                c.open ? "Anyone can build in it" : "Only you and your members can build in it", "Click to change"));
        inv.setItem(2, button(Material.PLAYER_HEAD, "Members (" + c.members.size() + "/" + Camp.MAX_MEMBERS + ")",
                "Who can build in it", "Click to add or remove"));
        inv.setItem(3, button(Material.valueOf(c.color.name() + "_DYE"), "Color: " + pretty(c.color),
                "Its floor, Cube walls and visible air shield", "Click to pick"));
        inv.setItem(4, button(c.showShield ? Material.LIGHT_BLUE_STAINED_GLASS : Material.GLASS,
                c.showShield ? "Air shield: shown" : "Air shield: hidden",
                "Faint particles in the camp's color on its walls and ceiling", "Click to change"));
        inv.setItem(LOOK_SLOT, lookButton());
        inv.setItem(8, button(Material.BOOK, "Camp " + c.id, "Owner: " + c.ownerName, "Size: " + w + "x" + w,
                c.cube ? "Cube camp" : "Air shield walls", "Punch the camp node to see its area",
                "Sneak-punch the camp node to pack it up"));
        inv.setItem(18, button(Material.GRAY_STAINED_GLASS_PANE, "Size Upgrades", "Each grows the camp by 3 on each",
                "side; taking one out shrinks it", "(what was cut off comes back)"));
        for (int i = 0; i < SIZE_SLOTS.length; i++) {
            inv.setItem(SIZE_SLOTS[i], i < c.size ? plugin.items().make(CampItems.Kind.SIZE, 1)
                    : button(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "Empty", "Put a Camp Size Upgrade here"));
        }
        inv.setItem(24, button(Material.GRAY_STAINED_GLASS_PANE, "Cube Upgrade", "Walls and a ceiling of camp base"));
        inv.setItem(CUBE_SLOT, c.cube ? plugin.items().make(CampItems.Kind.CUBE, 1)
                : button(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "Empty", "Put a Camp Cube Upgrade here"));
    }

    /** The packed camp's look: the item it looks like, or a lodestone. */
    private ItemStack lookButton() {
        String[] lore = c.look == null
                ? new String[] {"How the camp looks while it's packed up", "Click with an item to copy its look",
                        "(the item stays yours)"}
                : new String[] {"How the camp looks while it's packed up", "Click with an item to copy its look",
                        "(the item stays yours)", "Click with nothing to go back to a lodestone"};
        ItemStack b = button(Material.LODESTONE, c.look == null ? "Looks like: a camp"
                : "Looks like: " + c.look.replaceFirst("^minecraft:", "").replace('_', ' '), lore);
        NamespacedKey key = c.look == null ? null : NamespacedKey.fromString(c.look);
        if (key != null) b.editMeta(meta -> meta.setItemModel(key));
        return b;
    }

    static String pretty(DyeColor color) {
        String s = color.name().toLowerCase().replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    @Override
    protected void click(InventoryClickEvent e, int slot) {
        if (!c.isPlaced()) {
            viewer.closeInventory();
            return;
        }
        CampItems items = plugin.items();
        if (slot < 0) {                       // shift-click an upgrade up from the inventory
            if (!e.isShiftClick()) return;
            ItemStack item = e.getCurrentItem();
            if (items.is(item, CampItems.Kind.SIZE)) addUpgrade(item, false);
            else if (items.is(item, CampItems.Kind.CUBE)) addUpgrade(item, true);
            return;
        }
        switch (slot) {
            case 0 -> plugin.prompts().ask(viewer, "New name for " + c.name + "?", name -> {
                c.name = name.length() > 40 ? name.substring(0, 40) : name;
                plugin.store().save(c);
                viewer.sendMessage(Component.text("Renamed to " + c.name + ".", NamedTextColor.GREEN));
            });
            case 1 -> {
                c.open = !c.open;
                plugin.store().save(c);
                refresh();
            }
            case 2 -> new MembersMenu(plugin, viewer, c).open();
            case 3 -> new ColorMenu(plugin, viewer, c).open();
            case 4 -> {
                c.showShield = !c.showShield;
                plugin.store().save(c);
                refresh();
            }
            case LOOK_SLOT -> {
                ItemStack cursor = viewer.getItemOnCursor();
                String look = cursor.getType().isAir() ? null : CampItems.lookOf(cursor);
                c.look = "minecraft:lodestone".equals(look) ? null : look;
                plugin.store().save(c);
                refresh();
            }
            default -> upgradeSlot(e, slot);
        }
    }

    private void upgradeSlot(InventoryClickEvent e, int slot) {
        CampItems items = plugin.items();
        ItemStack cursor = viewer.getItemOnCursor();
        boolean cube = slot == CUBE_SLOT;
        int index = -1;
        for (int i = 0; i < SIZE_SLOTS.length; i++) if (SIZE_SLOTS[i] == slot) index = i;
        if (!cube && index < 0) return;
        boolean filled = cube ? c.cube : index < c.size;
        if (filled) {                          // take it out
            if (!cursor.getType().isAir() && !(items.is(cursor, cube ? CampItems.Kind.CUBE : CampItems.Kind.SIZE)
                    && cursor.getAmount() < cursor.getMaxStackSize())) return;
            if (cube) {
                plugin.camps().setCube(c, false);
            } else {
                String why = plugin.camps().resize(c, c.size - 1, viewer);
                if (why != null) {
                    viewer.sendMessage(Component.text(why, NamedTextColor.RED));
                    return;
                }
            }
            ItemStack out = items.make(cube ? CampItems.Kind.CUBE : CampItems.Kind.SIZE, 1);
            if (cursor.getType().isAir()) viewer.setItemOnCursor(out);
            else cursor.add();
            refresh();
        } else if (items.is(cursor, cube ? CampItems.Kind.CUBE : CampItems.Kind.SIZE)) {
            addUpgrade(cursor, cube);
        }
    }

    /** One of the upgrade in `from` goes in (taken from that stack) if the camp has room for it. */
    private void addUpgrade(ItemStack from, boolean cube) {
        if (cube) {
            if (c.cube) return;
            from.subtract();
            plugin.camps().setCube(c, true);
        } else {
            if (c.size >= Camp.MAX_SIZE) return;
            String why = plugin.camps().resize(c, c.size + 1, viewer);
            if (why != null) {
                viewer.sendMessage(Component.text("The camp can't grow: " + why, NamedTextColor.RED));
                return;
            }
            from.subtract();
        }
        refresh();
    }

    /** Members: click one to remove them, or add someone by name. */
    static final class MembersMenu extends Menu {
        private final CampsPlugin plugin;
        private final Camp c;

        MembersMenu(CampsPlugin plugin, Player viewer, Camp c) {
            super(viewer, 3, "Members of " + c.name);
            this.plugin = plugin;
            this.c = c;
        }

        @Override
        protected void draw() {
            int i = 0;
            for (Map.Entry<UUID, String> m : c.members.entrySet()) {
                ItemStack head = button(Material.PLAYER_HEAD, m.getValue(), "Click to remove");
                head.editMeta(SkullMeta.class, meta -> meta.setOwningPlayer(Bukkit.getOfflinePlayer(m.getKey())));
                inv.setItem(i++, head);
            }
            if (c.members.size() < Camp.MAX_MEMBERS) inv.setItem(22, button(Material.EMERALD, "Add a member"));
            inv.setItem(26, button(Material.ARROW, "Back"));
        }

        @Override
        protected void click(InventoryClickEvent e, int slot) {
            if (slot == 26) {
                new ManageMenu(plugin, viewer, c).open();
            } else if (slot == 22 && c.members.size() < Camp.MAX_MEMBERS) {
                plugin.prompts().ask(viewer, "Who should be a member of " + c.name + "?", name -> {
                    OfflinePlayer o = Bukkit.getPlayerExact(name);
                    if (o == null) o = Bukkit.getOfflinePlayerIfCached(name);
                    if (o == null || o.getName() == null) {
                        viewer.sendMessage(Component.text("No player called " + name + " has been here.",
                                NamedTextColor.RED));
                    } else if (c.isOwner(o.getUniqueId())) {
                        viewer.sendMessage(Component.text("That's the owner.", NamedTextColor.RED));
                    } else if (c.members.size() < Camp.MAX_MEMBERS) {
                        c.members.put(o.getUniqueId(), o.getName());
                        plugin.store().save(c);
                        viewer.sendMessage(Component.text(o.getName() + " can build in " + c.name + " now.",
                                NamedTextColor.GREEN));
                    }
                    new MembersMenu(plugin, viewer, c).open();
                });
            } else if (slot >= 0 && slot < c.members.size()) {
                UUID who = c.members.keySet().stream().skip(slot).findFirst().orElse(null);
                if (who != null) {
                    c.members.remove(who);
                    plugin.store().save(c);
                    refresh();
                }
            }
        }
    }

    /** The camp's color; when some blocks have their own, whether to recolor those too. */
    static final class ColorMenu extends Menu {
        private final CampsPlugin plugin;
        private final Camp c;
        private DyeColor picked;

        ColorMenu(CampsPlugin plugin, Player viewer, Camp c) {
            super(viewer, 3, "Color of " + c.name);
            this.plugin = plugin;
            this.c = c;
        }

        @Override
        protected void draw() {
            if (picked == null) {
                DyeColor[] colors = DyeColor.values();
                for (int i = 0; i < colors.length; i++) {
                    inv.setItem(i, button(Material.valueOf(colors[i].name() + "_DYE"), pretty(colors[i]),
                            colors[i] == c.color ? "(now)" : "Click to pick"));
                }
            } else {
                inv.setItem(11, button(Material.valueOf(picked.name() + "_DYE"), "Recolor all blocks",
                        "Blocks with a color of their own too"));
                inv.setItem(15, button(Material.valueOf(c.color.name() + "_DYE"), "Only blocks without their own",
                        "Blocks with a color of their own keep it"));
            }
            inv.setItem(26, button(Material.ARROW, "Back"));
        }

        @Override
        protected void click(InventoryClickEvent e, int slot) {
            if (slot == 26) {
                new ManageMenu(plugin, viewer, c).open();
                return;
            }
            if (picked == null) {
                if (slot < 0 || slot >= DyeColor.values().length) return;
                picked = DyeColor.values()[slot];
                if (c.ownColors.isEmpty()) {
                    plugin.camps().recolor(c, picked, true);
                    new ManageMenu(plugin, viewer, c).open();
                } else {
                    refresh();
                }
            } else if (slot == 11 || slot == 15) {
                plugin.camps().recolor(c, picked, slot == 11);
                new ManageMenu(plugin, viewer, c).open();
            }
        }
    }
}
