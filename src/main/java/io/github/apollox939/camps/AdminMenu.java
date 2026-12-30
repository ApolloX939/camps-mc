package io.github.apollox939.camps;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

/** /camps_admin: every camp, 45 a page; click one to go there, repair its node, get its item or pack it up. */
public final class AdminMenu extends Menu {
    private static final int PER_PAGE = 45;

    private final CampsPlugin plugin;
    private final int page;

    public AdminMenu(CampsPlugin plugin, Player viewer, int page) {
        super(viewer, 6, "Camps (page " + (page + 1) + ")");
        this.plugin = plugin;
        this.page = page;
    }

    private List<Camp> camps() {
        return new ArrayList<>(plugin.store().all());
    }

    @Override
    protected void draw() {
        List<Camp> all = camps();
        for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < all.size(); i++) {
            Camp c = all.get(page * PER_PAGE + i);
            int w = c.box().sizeX();
            String where = c.isPlaced() ? c.world + " " + c.x + ", " + c.y + ", " + c.z : "Packed";
            inv.setItem(i, button(c.isPlaced() ? Material.LODESTONE : Material.CHEST, c.id + ": " + c.name,
                    "Owner: " + c.ownerName, where, w + "x" + w + (c.cube ? ", Cube" : ""), "Click for more"));
        }
        if (page > 0) inv.setItem(45, button(Material.ARROW, "Previous page"));
        if ((page + 1) * PER_PAGE < all.size()) inv.setItem(53, button(Material.ARROW, "Next page"));
        inv.setItem(49, button(Material.BOOK, all.size() + " camps", plugin.store().placed().size() + " set up"));
    }

    @Override
    protected void click(InventoryClickEvent e, int slot) {
        List<Camp> all = camps();
        if (slot == 45 && page > 0) new AdminMenu(plugin, viewer, page - 1).open();
        else if (slot == 53 && (page + 1) * PER_PAGE < all.size()) new AdminMenu(plugin, viewer, page + 1).open();
        else if (slot >= 0 && slot < PER_PAGE && page * PER_PAGE + slot < all.size()) {
            new CampMenu(plugin, viewer, all.get(page * PER_PAGE + slot), page).open();
        }
    }

    /** One camp, for an admin. */
    static final class CampMenu extends Menu {
        private final CampsPlugin plugin;
        private final Camp c;
        private final int page;

        CampMenu(CampsPlugin plugin, Player viewer, Camp c, int page) {
            super(viewer, 3, "Camp " + c.id + ": " + c.name);
            this.plugin = plugin;
            this.c = c;
            this.page = page;
        }

        @Override
        protected void draw() {
            if (c.isPlaced()) {
                inv.setItem(10, button(Material.ENDER_PEARL, "Go there"));
                inv.setItem(12, button(Material.LODESTONE, "Repair the camp node",
                        plugin.camps().hasNode(c) ? "It's there" : "It's missing"));
                inv.setItem(14, button(Material.CHEST, "Manage it", "Its window, as its owner sees it"));
                inv.setItem(16, button(Material.BARRIER, "Pack it up", "The camp item goes to you"));
            } else {
                inv.setItem(13, button(Material.LODESTONE, "Get its camp item"));
            }
            inv.setItem(26, button(Material.ARROW, "Back"));
        }

        @Override
        protected void click(InventoryClickEvent e, int slot) {
            if (slot == 26) {
                new AdminMenu(plugin, viewer, page).open();
                return;
            }
            if (c.isPlaced()) {
                World w = Bukkit.getWorld(c.world);
                switch (slot) {
                    case 10 -> {
                        if (w != null) viewer.teleport(new Location(w, c.x + 0.5, c.y + 1, c.z + 2.5, 180f, 0f));
                        viewer.closeInventory();
                    }
                    case 12 -> {
                        plugin.camps().repairNode(c);
                        refresh();
                    }
                    case 14 -> new ManageMenu(plugin, viewer, c).open();
                    case 16 -> {
                        viewer.closeInventory();
                        String why = plugin.camps().pack(c, null, viewer);
                        viewer.sendMessage(why == null
                                ? Component.text("Packed up camp " + c.id + ".", NamedTextColor.GREEN)
                                : Component.text("It can't be packed: " + why, NamedTextColor.RED));
                    }
                    default -> {}
                }
            } else if (slot == 13) {
                CampService.give(viewer, plugin.items().camp(c));
                viewer.closeInventory();
            }
        }
    }
}
