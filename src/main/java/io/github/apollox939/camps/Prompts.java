package io.github.apollox939.camps;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

/** Asks a player to type something in chat (a camp name, a member, a code); "cancel" gives up. */
public final class Prompts implements Listener {
    private final Plugin plugin;
    private final Map<UUID, Consumer<String>> waiting = new ConcurrentHashMap<>();

    public Prompts(Plugin plugin) {
        this.plugin = plugin;
    }

    public void ask(Player p, String question, Consumer<String> answer) {
        p.closeInventory();
        waiting.put(p.getUniqueId(), answer);
        p.sendMessage(Component.text(question + " (type it in chat, or \"cancel\")", NamedTextColor.AQUA));
    }

    /** Drops the question a player hasn't answered yet. */
    public void forget(Player p) {
        waiting.remove(p.getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Consumer<String> answer = waiting.remove(e.getPlayer().getUniqueId());
        if (answer == null) return;
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (text.equalsIgnoreCase("cancel")) p.sendMessage(Component.text("Cancelled.", NamedTextColor.GRAY));
            else answer.accept(text);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        waiting.remove(e.getPlayer().getUniqueId());
    }
}
