package io.github.apollox939.camps;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** A chest window with buttons. Clicks are cancelled and handed to click(); the menu draws itself in draw(). */
public abstract class Menu implements InventoryHolder {
    protected final Inventory inv;
    protected final Player viewer;

    protected Menu(Player viewer, int rows, String title) {
        this.viewer = viewer;
        this.inv = Bukkit.createInventory(this, rows * 9, Component.text(title));
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }

    public void open() {
        inv.clear();
        draw();
        viewer.openInventory(inv);
    }

    /** Redraws without reopening. */
    public void refresh() {
        inv.clear();
        draw();
    }

    protected abstract void draw();

    /** A click in this window (slot >= 0) or in the player's own inventory below it (slot = -1 - their slot). */
    protected abstract void click(InventoryClickEvent e, int slot);

    protected void closed() {}

    public static ItemStack button(Material m, String name, String... lore) {
        ItemStack item = new ItemStack(m);
        item.editMeta(meta -> {
            meta.displayName(Component.text(name, NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            meta.lore(l);
        });
        return item;
    }

    /** Passes clicks, drags and closing to the menu they belong to. */
    public static final class Listen implements Listener {
        @EventHandler
        public void onClick(InventoryClickEvent e) {
            if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
            boolean top = e.getClickedInventory() == m.inv;
            // their own inventory works as usual (to pick an item up and drop it on a button), except what would
            // reach into the window: shift-clicks (handed to the menu) and double-click collecting
            if (e.getClickedInventory() != null && !top && !e.isShiftClick() && e.getClick() != ClickType.DOUBLE_CLICK) {
                return;
            }
            e.setCancelled(true);
            if (e.getClickedInventory() == null) return;
            m.click(e, top ? e.getSlot() : -1 - e.getSlot());
        }

        @EventHandler
        public void onDrag(InventoryDragEvent e) {
            if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
            for (int raw : e.getRawSlots()) {
                if (raw < m.inv.getSize()) {
                    e.setCancelled(true);
                    return;
                }
            }
        }

        @EventHandler
        public void onClose(InventoryCloseEvent e) {
            if (e.getInventory().getHolder() instanceof Menu m) m.closed();
        }
    }
}
