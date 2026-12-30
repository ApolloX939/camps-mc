package io.github.apollox939.camps;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;

/**
 * Camps' own protection: in a placed camp only its owner, its members and admins can build (anyone while it's
 * open). The camp's own blocks (node, floor, Cube walls) can't be dug; digging the node packs the camp up. Also the
 * air shield (liquids don't flow into the walls and ceiling or across them), and no explosions, fire spread, pistons
 * or mobs taking blocks in camps.
 */
public final class Protect implements Listener {
    private final CampsPlugin plugin;
    private final CampStore store;
    private final CampService camps;

    public Protect(CampsPlugin plugin, CampStore store, CampService camps) {
        this.plugin = plugin;
        this.store = store;
        this.camps = camps;
    }

    private Camp campAt(Block b) {
        return store.at(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
    }

    public boolean canBuild(Player p, Camp c) {
        return p.hasPermission(CampsPlugin.ADMIN) || c.canBuild(p.getUniqueId());
    }

    private void deny(Player p, Camp c) {
        p.sendActionBar(Component.text(c.name + " belongs to " + c.ownerName, NamedTextColor.RED));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        Camp c = campAt(b);
        if (c == null) return;
        Player p = e.getPlayer();
        if (b.getX() == c.x && b.getY() == c.y && b.getZ() == c.z) {
            e.setCancelled(true);
            packUp(p, c);
            return;
        }
        if (!canBuild(p, c)) {
            e.setCancelled(true);
            deny(p, c);
        } else if (camps.isCampBlock(c, b)) {
            e.setCancelled(true);
            p.sendActionBar(Component.text("That's part of the camp: sneak-punch it to change it",
                    NamedTextColor.YELLOW));
        }
    }

    /** The owner (or an admin) packs the camp up, into their inventory. */
    public void packUp(Player p, Camp c) {
        if (!c.isOwner(p.getUniqueId()) && !p.hasPermission(CampsPlugin.ADMIN)) {
            p.sendMessage(Component.text("Only " + c.ownerName + " can pack up this camp.", NamedTextColor.RED));
            return;
        }
        if (p.getInventory().firstEmpty() < 0) {
            p.sendMessage(Component.text("You need room in your inventory for the camp.", NamedTextColor.RED));
            return;
        }
        String why = camps.pack(c, p, p);
        if (why != null) p.sendMessage(Component.text("The camp can't be packed up: " + why, NamedTextColor.RED));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Block b = e.getBlock();
        Camp c = campAt(b);
        if (c == null) return;
        if (!canBuild(e.getPlayer(), c)) {
            e.setCancelled(true);
            deny(e.getPlayer(), c);
            return;
        }
        // built into an opening: it's the player's block now
        String k = c.keyAt(b.getX(), b.getY(), b.getZ());
        if (c.shell.remove(k)) {
            c.walls.remove(k);
            c.ownColors.remove(k);
            store.save(c);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        Camp c = campAt(e.getBlock());
        if (c != null && !canBuild(e.getPlayer(), c)) {
            e.setCancelled(true);
            deny(e.getPlayer(), c);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFill(PlayerBucketFillEvent e) {
        Camp c = campAt(e.getBlock());
        if (c != null && !canBuild(e.getPlayer(), c)) {
            e.setCancelled(true);
            deny(e.getPlayer(), c);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null) return;
        Camp c = campAt(b);
        if (c == null || canBuild(e.getPlayer(), c)) return;
        if (b.getX() == c.x && b.getY() == c.y && b.getZ() == c.z) return;     // the node: CampListener
        if (e.getAction() == Action.PHYSICAL
                || (e.getAction() == Action.RIGHT_CLICK_BLOCK && b.getType().isInteractable())) {
            e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            if (e.getAction() != Action.PHYSICAL) deny(e.getPlayer(), c);
        }
    }

    private Player playerOf(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHurt(EntityDamageByEntityEvent e) {
        Entity v = e.getEntity();
        if (v instanceof Player || v instanceof Monster) return;
        Player p = playerOf(e.getDamager());
        if (p == null) return;
        Camp c = campAt(v.getLocation().getBlock());
        if (c != null && !canBuild(p, c)) {
            e.setCancelled(true);
            deny(p, c);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHanging(HangingBreakEvent e) {
        Camp c = campAt(e.getEntity().getLocation().getBlock());
        if (c == null) return;
        if (e.getCause() == HangingBreakEvent.RemoveCause.EXPLOSION) {
            e.setCancelled(true);
        } else if (e instanceof HangingBreakByEntityEvent be) {
            Player p = playerOf(be.getRemover());
            if (p != null && !canBuild(p, c)) {
                e.setCancelled(true);
                deny(p, c);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEntityUse(PlayerInteractEntityEvent e) {
        Entity v = e.getRightClicked();
        if (!(v instanceof org.bukkit.entity.ItemFrame)) return;
        Camp c = campAt(v.getLocation().getBlock());
        if (c != null && !canBuild(e.getPlayer(), c)) {
            e.setCancelled(true);
            deny(e.getPlayer(), c);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        Camp c = campAt(e.getRightClicked().getLocation().getBlock());
        if (c != null && !canBuild(e.getPlayer(), c)) {
            e.setCancelled(true);
            deny(e.getPlayer(), c);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> campAt(b) != null);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> campAt(b) != null);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (campAt(e.getBlock()) != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (e.getCause() == BlockIgniteEvent.IgniteCause.SPREAD && campAt(e.getBlock()) != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent e) {
        if (e.getSource().getType() == org.bukkit.Material.FIRE && campAt(e.getBlock()) != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onMobBlock(EntityChangeBlockEvent e) {
        if (e.getEntity() instanceof Player || e.getEntity() instanceof FallingBlock) return;
        if (campAt(e.getBlock()) != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPistonOut(BlockPistonExtendEvent e) {
        if (pistonCrosses(e.getBlock(), e.getBlocks(), e.getDirection())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPistonIn(BlockPistonRetractEvent e) {
        if (pistonCrosses(e.getBlock(), e.getBlocks(), e.getDirection())) e.setCancelled(true);
    }

    /** A piston may only move blocks within the camp it's in (or outside camps), and never a camp's own blocks. */
    private boolean pistonCrosses(Block piston, List<Block> moved, org.bukkit.block.BlockFace dir) {
        Camp home = campAt(piston);
        for (Block b : moved) {
            Camp from = campAt(b);
            Camp to = campAt(b.getRelative(dir));
            if (from != home || to != home) return true;
            if (from != null && camps.isCampBlock(from, b)) return true;
        }
        Camp head = campAt(piston.getRelative(dir));
        return head != home;
    }

    /** The air shield: no liquid flows into a camp's walls or ceiling, or into or out of a camp. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (!plugin.airShield()) return;
        Block from = e.getBlock(), to = e.getToBlock();
        if (!from.isLiquid()) return;     // (dragon eggs teleporting also fire this)
        for (Camp c : store.placedIn(to.getWorld().getName())) {
            Box box = c.box();
            boolean inFrom = box.contains(from.getX(), from.getY(), from.getZ());
            boolean inTo = box.contains(to.getX(), to.getY(), to.getZ());
            if (inFrom != inTo || box.isWall(to.getX(), to.getY(), to.getZ())) {
                e.setCancelled(true);
                return;
            }
        }
    }
}
