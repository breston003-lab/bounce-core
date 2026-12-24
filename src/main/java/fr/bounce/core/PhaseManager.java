package fr.bounce.core;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * /start bouncesmp : compte à rebours 10 -> 1, puis balise au 0 0 et annonce de la Phase 1.
 */
public final class PhaseManager implements TabExecutor {

    private final BounceCore plugin;
    private final File dataFile;

    /** La Phase 1 a déjà été lancée (sauvegardé dans data.yml). */
    private boolean started;
    /** Un compte à rebours est en cours. */
    private boolean counting;

    PhaseManager(BounceCore plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
        this.started = YamlConfiguration.loadConfiguration(dataFile).getBoolean("phase1-started", false);
    }

    boolean isStarted() {
        return started;
    }

    // ------------------------------------------------------------------ commande

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        // On accepte "/start bouncesmp" et "/start bounce smp".
        int next;
        if (args.length >= 1 && args[0].equalsIgnoreCase("bouncesmp")) {
            next = 1;
        } else if (args.length >= 2 && args[0].equalsIgnoreCase("bounce") && args[1].equalsIgnoreCase("smp")) {
            next = 2;
        } else {
            Msg.send(sender, "<red>Utilisation : /start bouncesmp");
            return true;
        }
        boolean force = args.length > next && args[next].equalsIgnoreCase("force");

        if (counting) {
            Msg.send(sender, "<yellow>Le compte à rebours est déjà en cours.");
            return true;
        }
        if (started && !force) {
            Msg.send(sender, "<yellow>La Phase 1 est déjà lancée. Pour la relancer : <white>/start bouncesmp force");
            return true;
        }

        startCountdown();
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.add("bouncesmp");
        } else if (args.length == 2) {
            if (args[0].equalsIgnoreCase("bouncesmp")) {
                out.add("force");
            } else if (args[0].equalsIgnoreCase("bounce")) {
                out.add("smp");
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("bounce") && args[1].equalsIgnoreCase("smp")) {
            out.add("force");
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.startsWith(last));
        return out;
    }

    // ------------------------------------------------------------------ compte à rebours

    private void startCountdown() {
        counting = true;
        final int seconds = Math.max(1, plugin.getConfig().getInt("countdown-seconds", 10));

        new BukkitRunnable() {
            int left = seconds;

            @Override
            public void run() {
                if (left <= 0) {
                    cancel();
                    counting = false;
                    launchPhase1();
                    return;
                }
                showNumber(left, seconds);
                left--;
            }
        }.runTaskTimer(plugin, 0L, 20L); // une fois par seconde
    }

    private void showNumber(int n, int total) {
        String color = n <= 3 ? "<red>" : n <= 5 ? "<gold>" : "<yellow>";
        Title title = Title.title(
                Msg.parse(color + "<bold>" + n),
                Msg.parse("<gray>Le <aqua>BounceSMP <gray>commence bientôt..."),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ofMillis(100)));

        // Les notes montent de plus en plus aiguës quand on approche de la fin.
        float pitch = 0.6f + 1.4f * (total - n) / Math.max(1, total - 1);

        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showTitle(title);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, pitch);
        }
        if (n == total) {
            Bukkit.broadcast(Msg.parse(Msg.PREFIX + "<white>Le BounceSMP démarre dans <yellow>" + n + " secondes<white> !"));
        }
    }

    // ------------------------------------------------------------------ lancement de la Phase 1

    private void launchPhase1() {
        started = true;
        saveState();

        placeBeacon();

        FileConfiguration c = plugin.getConfig();
        Component title = Msg.parse(c.getString("phase1.title", "<aqua><bold><underlined>Phase 1"));
        Component subtitle = Msg.parse(c.getString("phase1.subtitle", "<green>Une nouvelle ère"));
        Title t = Title.title(title, subtitle,
                Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(4), Duration.ofSeconds(1)));

        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showTitle(t);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 1f);
        }
        for (String line : c.getStringList("phase1.chat")) {
            Bukkit.broadcast(Msg.parse(line));
        }
    }

    /**
     * Place une balise (sans pyramide) à la place du bloc le plus haut de (x, z).
     * Exemple : si le bloc le plus haut est à Y = 89, la balise est à Y = 89.
     */
    private void placeBeacon() {
        FileConfiguration c = plugin.getConfig();
        if (!c.getBoolean("beacon.enabled", true)) {
            return;
        }
        World world = overworld();
        if (world == null) {
            plugin.getLogger().warning("Balise non placée : aucun monde Overworld trouvé.");
            return;
        }
        int x = c.getInt("beacon.x", 0);
        int z = c.getInt("beacon.z", 0);

        try {
            world.getChunkAt(x >> 4, z >> 4).load(true); // charge (ou génère) la zone
            int y = world.getHighestBlockYAt(x, z);
            world.getBlockAt(x, y, z).setType(Material.BEACON);
            plugin.getLogger().info("Balise placée en " + x + " " + y + " " + z + " (" + world.getName() + ").");
        } catch (RuntimeException ex) {
            plugin.getLogger().severe("Impossible de placer la balise : " + ex);
        }
    }

    private World overworld() {
        for (World w : Bukkit.getWorlds()) {
            if (w.getEnvironment() == World.Environment.NORMAL) {
                return w; // le premier monde est le monde principal du serveur
            }
        }
        return null;
    }

    private void saveState() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("phase1-started", started);
        try {
            plugin.getDataFolder().mkdirs();
            y.save(dataFile);
        } catch (IOException ex) {
            plugin.getLogger().severe("Impossible de sauvegarder data.yml : " + ex.getMessage());
        }
    }
}
