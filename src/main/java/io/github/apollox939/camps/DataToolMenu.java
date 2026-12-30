package io.github.apollox939.camps;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/**
 * The Camp Data Tool: put a packed camp in to copy it as a code or list its blocks; paste a code to get a new camp
 * (it uses up an empty camp item from your inventory).
 */
public final class DataToolMenu extends Menu {
    static final int SLOT = 4;
    public static final String PASTE = "camps.paste";

    private final CampsPlugin plugin;
    private ItemStack held;                 // the camp item put in, given back when the window closes

    public DataToolMenu(CampsPlugin plugin, Player viewer) {
        super(viewer, 3, "Camp Data Tool");
        this.plugin = plugin;
    }

    private Camp heldCamp() {
        int id = plugin.items().campId(held);
        return id == 0 ? null : plugin.store().get(id);
    }

    @Override
    protected void draw() {
        inv.setItem(SLOT, held != null ? held
                : button(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "Put a camp here", "A packed camp, to copy it"));
        inv.setItem(11, button(Material.PAPER, "Copy as a code", "Gives a code for the camp put in",
                "(only its owner can copy it)"));
        if (viewer.hasPermission(PASTE)) {
            inv.setItem(13, button(Material.WRITABLE_BOOK, "Paste a code", "Makes a new camp from a code",
                    "Uses up an empty camp from your inventory"));
        }
        inv.setItem(15, button(Material.BOOK, "Blocks list", "What the camp put in is made of,",
                "or a code's camp if none is put in"));
    }

    @Override
    protected void click(InventoryClickEvent e, int slot) {
        CampItems items = plugin.items();
        if (slot < 0) {
            ItemStack item = e.getCurrentItem();
            if (e.isShiftClick() && held == null && items.is(item, CampItems.Kind.CAMP)) {
                held = item.asOne();
                item.subtract();
                refresh();
            }
            return;
        }
        switch (slot) {
            case SLOT -> {
                ItemStack cursor = viewer.getItemOnCursor();
                if (held != null && cursor.getType().isAir()) {
                    viewer.setItemOnCursor(held);
                    held = null;
                } else if (held == null && items.is(cursor, CampItems.Kind.CAMP)) {
                    held = cursor.asOne();
                    cursor.subtract();
                    viewer.setItemOnCursor(cursor);
                }
                refresh();
            }
            case 11 -> copy();
            case 13 -> {
                if (viewer.hasPermission(PASTE)) paste();
            }
            case 15 -> blocks();
            default -> {}
        }
    }

    private void copy() {
        Camp c = heldCamp();
        if (c == null) {
            msg("Put a packed camp in first (an empty camp has nothing to copy).", NamedTextColor.RED);
            return;
        }
        if (!c.isOwner(viewer.getUniqueId()) && !viewer.hasPermission(CampsPlugin.ADMIN)) {
            msg("Only " + c.ownerName + " can copy " + c.name + ".", NamedTextColor.RED);
            return;
        }
        if (c.isPlaced() || !Region.exists(plugin.store().folder(c), "base")) {
            msg("Only a packed camp can be copied.", NamedTextColor.RED);
            return;
        }
        try {
            String code = CampCodes.pretty(plugin.codes().copy(c));
            viewer.sendMessage(Component.text("Code for " + c.name + ": ", NamedTextColor.GREEN)
                    .append(Component.text(code, NamedTextColor.AQUA)
                            .clickEvent(ClickEvent.copyToClipboard(code))
                            .hoverEvent(HoverEvent.showText(Component.text("Click to copy")))));
            plugin.getLogger().info(viewer.getName() + " copied camp " + c.id + " as " + code);
        } catch (IOException ex) {
            plugin.getLogger().warning("Couldn't copy camp " + c.id + ": " + ex);
            msg("The camp couldn't be copied.", NamedTextColor.RED);
        }
    }

    private void paste() {
        plugin.prompts().ask(viewer, "Which code?", text -> {
            String code = CampCodes.normalize(text);
            if (!plugin.codes().exists(code)) {
                msg("There's no camp code " + text + ".", NamedTextColor.RED);
                return;
            }
            ItemStack empty = null;
            for (ItemStack i : viewer.getInventory().getStorageContents()) {
                if (plugin.items().is(i, CampItems.Kind.CAMP) && plugin.items().campId(i) == 0) {
                    empty = i;
                    break;
                }
            }
            if (empty == null) {
                msg("You need an empty camp in your inventory to paste a code into.", NamedTextColor.RED);
                return;
            }
            try {
                Camp c = plugin.codes().paste(code, viewer.getUniqueId(), viewer.getName());
                empty.subtract();
                CampService.give(viewer, plugin.items().camp(c));
                msg("Made camp " + c.id + " (" + c.name + ") from " + CampCodes.pretty(code) + ".",
                        NamedTextColor.GREEN);
                plugin.getLogger().info(viewer.getName() + " pasted " + code + " as camp " + c.id);
            } catch (IOException ex) {
                plugin.getLogger().warning("Couldn't paste " + code + ": " + ex);
                msg("The code couldn't be pasted.", NamedTextColor.RED);
            }
        });
    }

    private void blocks() {
        Camp c = heldCamp();
        if (c != null) {
            if (c.isPlaced() || !Region.exists(plugin.store().folder(c), "base")) {
                msg("Only a packed camp's blocks can be listed.", NamedTextColor.RED);
                return;
            }
            list(c.name, plugin.store().folder(c), "base");
            return;
        }
        if (held != null) {
            msg("That camp is empty.", NamedTextColor.GRAY);
            return;
        }
        plugin.prompts().ask(viewer, "Which code?", text -> {
            String code = CampCodes.normalize(text);
            if (!plugin.codes().exists(code)) msg("There's no camp code " + text + ".", NamedTextColor.RED);
            else list(CampCodes.pretty(code), plugin.codes().dir(), code);
        });
    }

    private void list(String what, java.io.File folder, String name) {
        try {
            Map<Material, Integer> count = CampCodes.materials(folder, name);
            List<Map.Entry<Material, Integer>> rows = new ArrayList<>(count.entrySet());
            rows.sort((a, b) -> b.getValue() - a.getValue());
            msg("Blocks in " + what + ":", NamedTextColor.AQUA);
            for (Map.Entry<Material, Integer> r : rows) {
                msg("  " + r.getValue() + " x " + r.getKey().getKey().getKey().replace('_', ' '), NamedTextColor.GRAY);
            }
        } catch (IOException ex) {
            msg("The blocks couldn't be read.", NamedTextColor.RED);
        }
    }

    private void msg(String s, NamedTextColor color) {
        viewer.sendMessage(Component.text(s, color));
    }

    @Override
    protected void closed() {
        if (held != null) {
            CampService.give(viewer, held);
            held = null;
        }
    }
}
