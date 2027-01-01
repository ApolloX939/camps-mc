package io.github.apollox939.camps;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BlockIterator;
import org.bukkit.util.RayTraceResult;

/**
 * What players do with camps: place a camp item to set it up, use its camp node (right-click: manage it; punch:
 * show its area), sneak-punch camp blocks to change them, dye them, and use the Camp Data Tool.
 */
public final class CampListener implements Listener {
    /** A punch is followed by an arm swing (seen as punching the air): that one isn't a punch of its own. */
    private static final long SWING_MS = 300;

    private final CampsPlugin plugin;
    private final java.util.Map<java.util.UUID, Long> punched = new java.util.HashMap<>();

    public CampListener(CampsPlugin plugin) {
        this.plugin = plugin;
    }

    private static void say(Player p, String s, NamedTextColor color) {
        p.sendMessage(Component.text(s, color));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent e) {
        CampItems.Kind kind = plugin.items().kind(e.getItemInHand());
        if (kind == null) return;
        e.setCancelled(true);                              // parts and upgrades aren't blocks
        if (kind != CampItems.Kind.CAMP) return;
        Player p = e.getPlayer();
        EquipmentSlot hand = e.getHand();
        ItemStack placed = e.getItemInHand().clone();
        Block at = e.getBlockPlaced();
        Bukkit.getScheduler().runTask(plugin, () -> {
            ItemStack held = p.getInventory().getItem(hand);
            if (!p.isOnline() || !held.isSimilar(placed)) return;
            String why = plugin.camps().place(p, held, at);
            if (why != null) {
                say(p, "The camp can't be set up here: " + why + ".", NamedTextColor.RED);
                return;
            }
            held.subtract();
            p.getInventory().setItem(hand, held);
            say(p, "Camp set up. Right-click its camp node to manage it; sneak-punch it to pack the camp up.",
                    NamedTextColor.GREEN);
        });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (e.getHand() == EquipmentSlot.OFF_HAND) return;
        ItemStack hand = e.getItem();
        if (plugin.items().is(hand, CampItems.Kind.TOOL)
                && (e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK)) {
            e.setCancelled(true);
            new DataToolMenu(plugin, p).open();
            return;
        }
        if (e.getAction() == Action.LEFT_CLICK_AIR) {
            Long last = punched.get(p.getUniqueId());
            if (p.isSneaking() && (last == null || System.currentTimeMillis() - last > SWING_MS)) closeOpening(p);
            return;
        }
        if (e.getAction() == Action.LEFT_CLICK_BLOCK) punched.put(p.getUniqueId(), System.currentTimeMillis());
        Block b = e.getClickedBlock();
        if (b == null) return;
        // an opening (air) between the player and the block they punched, or just beside the block they punched
        if (e.getAction() == Action.LEFT_CLICK_BLOCK && p.isSneaking()
                && (closeOpening(p) || closeOpeningBeside(p, b))) {
            e.setCancelled(true);
            return;
        }
        Camp c = plugin.store().at(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
        if (c == null) return;
        boolean node = b.getX() == c.x && b.getY() == c.y && b.getZ() == c.z;
        if (node) {
            if (e.getAction() == Action.RIGHT_CLICK_BLOCK) {
                e.setCancelled(true);
                if (c.isOwner(p.getUniqueId()) || p.hasPermission(CampsPlugin.ADMIN)) {
                    new ManageMenu(plugin, p, c).open();
                } else {
                    say(p, c.name + " (" + c.ownerName + "'s camp)" + (c.canBuild(p.getUniqueId())
                            ? ": you can build in it." : "."), NamedTextColor.AQUA);
                }
            } else if (e.getAction() == Action.LEFT_CLICK_BLOCK) {
                if (p.isSneaking()) {
                    e.setCancelled(true);
                    plugin.protect().packUp(p, c);
                } else {
                    plugin.visuals().toggleFrame(p, c);      // (digging it with a tool still packs it too)
                }
            }
            return;
        }
        if (!plugin.protect().canBuild(p, c) || !plugin.camps().isCampBlock(c, b)) return;
        if (e.getAction() == Action.LEFT_CLICK_BLOCK && p.isSneaking()) {
            e.setCancelled(true);
            plugin.camps().cycle(c, b);
        } else if (e.getAction() == Action.RIGHT_CLICK_BLOCK && hand != null && plugin.individualColors()) {
            DyeColor dye = CampBlocks.dye(hand.getType());
            if (dye != null) {
                e.setCancelled(true);
                if (dye == CampBlocks.color(b.getType())) return;
                plugin.camps().colorBlock(c, b, dye == c.color ? null : dye);
                if (p.getGameMode() != org.bukkit.GameMode.CREATIVE) hand.subtract();
            } else if (hand.getType() == Material.WATER_BUCKET && c.ownColors.containsKey(c.keyAt(b.getX(), b.getY(),
                    b.getZ()))) {
                e.setCancelled(true);                     // washes its own color off, back to the camp's
                plugin.camps().colorBlock(c, b, null);
            }
        }
    }

    /**
     * Sneak-punching an opening (it's air, so the punch goes through it to whatever is behind, or to nothing): the
     * first opening along the player's line of sight, within reach, turns back to base. True if one did.
     */
    private boolean closeOpening(Player p) {
        BlockIterator it = new BlockIterator(p.getEyeLocation(), 0, 5);
        while (it.hasNext()) {
            Block b = it.next();
            if (!b.getType().isAir()) return false;        // a block before any opening
            if (close(p, b)) return true;
        }
        return false;
    }

    /** How close to an opening's edge (in blocks) a punch on the block beside it still counts as aimed at it. */
    static final double NEAR_OPENING = 0.25;

    /**
     * Sneak-punching a block just beside an opening (the crosshair within NEAR_OPENING of the edge they share): the
     * player most likely meant the opening, so it turns back to base instead. True if one did.
     */
    private boolean closeOpeningBeside(Player p, Block punched) {
        RayTraceResult hit = p.rayTraceBlocks(6);
        if (hit == null || !punched.equals(hit.getHitBlock()) || hit.getHitBlockFace() == null) return false;
        for (BlockFace side : Aim.nearSides(hit.getHitPosition(), punched.getX(), punched.getY(), punched.getZ(),
                hit.getHitBlockFace(), NEAR_OPENING)) {
            Block b = punched.getRelative(side);
            if (b.getType().isAir() && close(p, b)) return true;
        }
        return false;
    }

    /** If b is an opening in a camp's walls that p can build in, turns it back to base. True if it did. */
    private boolean close(Player p, Block b) {
        Camp c = plugin.store().at(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
        if (c == null) return false;
        String k = c.keyAt(b.getX(), b.getY(), b.getZ());
        if (c.walls.get(k) != Camp.Wall.OPENING || !c.shell.contains(k) || !plugin.protect().canBuild(p, c)) {
            return false;
        }
        plugin.camps().cycle(c, b);
        return true;
    }

    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent e) {
        punched.remove(e.getPlayer().getUniqueId());
    }

    /** Camp items only go into the camp recipes. */
    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        if (e.getRecipe() instanceof Keyed k && k.getKey().getNamespace().equals(plugin.getName().toLowerCase())) {
            return;
        }
        for (ItemStack i : e.getInventory().getMatrix()) {
            if (plugin.items().kind(i) != null) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }
}
