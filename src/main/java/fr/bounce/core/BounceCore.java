package fr.bounce.core;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/** Bounce C.O.R.E : classe principale du plugin. */
public final class BounceCore extends JavaPlugin {

    @Override
    public void onEnable() {
        saveDefaultConfig();

        PluginCommand start = getCommand("start");
        if (start == null) {
            getLogger().severe("La commande /start est introuvable dans plugin.yml : plugin désactivé.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        PhaseManager phase = new PhaseManager(this);
        start.setExecutor(phase);
        start.setTabCompleter(phase);

        PhaseRules rules = new PhaseRules(this, phase);
        getServer().getPluginManager().registerEvents(rules, this);
        rules.startTasks();

        getServer().getPluginManager().registerEvents(new SpearManager(this), this);

        getLogger().info("Bounce C.O.R.E activé.");
    }
}
