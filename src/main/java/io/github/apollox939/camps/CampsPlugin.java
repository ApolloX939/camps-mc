package io.github.apollox939.camps;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/** Camps: a camp you carry in your pocket, set up anywhere and pack up again with everything in it. */
public final class CampsPlugin extends JavaPlugin {
    public static final String ADMIN = "camps.admin";

    private CampStore store;
    private CampItems items;
    private CampService camps;
    private CampCodes codes;
    private Protect protect;
    private Prompts prompts;
    private Visuals visuals;
    private List<NamespacedKey> recipes = List.of();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        store = new CampStore(new File(getDataFolder(), "camps"), getLogger());
        store.load();
        items = new CampItems(this);
        if (getConfig().getBoolean("craft", true)) recipes = items.addRecipes();
        camps = new CampService(this, store, items, new BuildCheck(getLogger()));
        codes = new CampCodes(new File(getDataFolder(), "codes"), store);
        protect = new Protect(this, store, camps);
        prompts = new Prompts(this);
        visuals = new Visuals(this);
        var pm = getServer().getPluginManager();
        pm.registerEvents(protect, this);
        pm.registerEvents(new CampListener(this), this);
        pm.registerEvents(prompts, this);
        pm.registerEvents(new Menu.Listen(), this);
        Commands commands = new Commands(this);
        for (String name : new String[] {"camp_recover", "camp_transfer", "camp_give", "camps_admin", "camps"}) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) {
                cmd.setExecutor(commands);
                cmd.setTabCompleter(commands);
            }
        }
        Bukkit.getScheduler().runTaskTimer(this, visuals, 20L, 10L);
        getLogger().info(store.all().size() + " camps, " + store.placed().size() + " set up");
    }

    @Override
    public void onDisable() {
        for (NamespacedKey k : recipes) Bukkit.removeRecipe(k);
    }

    public CampStore store() {
        return store;
    }

    public CampItems items() {
        return items;
    }

    public CampService camps() {
        return camps;
    }

    public CampCodes codes() {
        return codes;
    }

    public Protect protect() {
        return protect;
    }

    public Prompts prompts() {
        return prompts;
    }

    public Visuals visuals() {
        return visuals;
    }

    public Set<String> disabledWorlds() {
        return new HashSet<>(getConfig().getStringList("disabled-worlds"));
    }

    /** Blocks kept free between camps. */
    public int gap() {
        return Math.max(0, getConfig().getInt("gap", 1));
    }

    public boolean airShield() {
        return getConfig().getBoolean("air-shield", true);
    }

    public boolean individualColors() {
        return getConfig().getBoolean("individual-colors", true);
    }
}
