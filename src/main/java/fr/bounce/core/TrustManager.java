package fr.bounce.core;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/** /trust et /untrust : empêche d'attaquer les joueurs en confiance. */
public final class TrustManager implements Listener, TabExecutor {

    private final BounceCore plugin;
    private final File file;
    /** Pour chaque joueur : la liste des joueurs auxquels il fait confiance. */
    private final Map<UUID, Set<UUID>> trusted = new HashMap<>();

    TrustManager(BounceCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "trust.yml");
        load();
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String key : y.getKeys(false)) {
            try {
                Set<UUID> set = new HashSet<>();
                for (String s : y.getStringList(key)) {
                    set.add(UUID.fromString(s));
                }
                trusted.put(UUID.fromString(key), set);
            } catch (IllegalArgumentException ignored) {
                plugin.getLogger().warning("trust.yml : entrée invalide ignorée (" + key + ")");
            }
        }
    }

    void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Set<UUID>> en : trusted.entrySet()) {
            List<String> list = new ArrayList<>();
            for (UUID u : en.getValue()) {
                list.add(u.toString());
            }
            y.set(en.getKey().toString(), list);
        }
        try {
            file.getParentFile().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Impossible de sauvegarder trust.yml : " + ex.getMessage());
        }
    }

    // ------------------------------------------------------------------ commandes

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            Msg.send(sender, "<red>Cette commande est réservée aux joueurs.");
            return true;
        }
        if (args.length != 1) {
            Msg.send(p, "<red>Utilisation : /" + cmd.getName() + " [joueur]");
            return true;
        }

        OfflinePlayer target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            target = Bukkit.getOfflinePlayerIfCached(args[0]);
        }
        if (target == null) {
            Msg.send(p, "<red>Joueur introuvable : <name>", Placeholder.unparsed("name", args[0]));
            return true;
        }
        if (target.getUniqueId().equals(p.getUniqueId())) {
            Msg.send(p, "<red>Vous ne pouvez pas vous mettre en confiance vous-même.");
            return true;
        }

        String name = target.getName() != null ? target.getName() : args[0];
        Set<UUID> set = trusted.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>());

        if (cmd.getName().equalsIgnoreCase("trust")) {
            if (!set.add(target.getUniqueId())) {
                Msg.send(p, "<yellow><name> <red>est déjà en confiance.", Placeholder.unparsed("name", name));
                return true;
            }
            save();
            Msg.send(p, "<green>Vous avez mis en confiance <yellow><name><green>, "
                    + "désormais vous ne pouvez pas l'attaquer !", Placeholder.unparsed("name", name));
        } else {
            if (!set.remove(target.getUniqueId())) {
                Msg.send(p, "<yellow><name> <red>n'est pas en confiance.", Placeholder.unparsed("name", name));
                return true;
            }
            save();
            Msg.send(p, "<green>Vous n'avez plus confiance en <yellow><name><green>, "
                    + "vous pouvez de nouveau l'attaquer.", Placeholder.unparsed("name", name));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length != 1) {
            return out;
        }
        String start = args[0].toLowerCase(Locale.ROOT);
        if (cmd.getName().equalsIgnoreCase("untrust") && sender instanceof Player p) {
            for (UUID u : trusted.getOrDefault(p.getUniqueId(), Set.of())) {
                String n = Bukkit.getOfflinePlayer(u).getName();
                if (n != null && n.toLowerCase(Locale.ROOT).startsWith(start)) {
                    out.add(n);
                }
            }
        } else {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getName().toLowerCase(Locale.ROOT).startsWith(start)) {
                    out.add(online.getName());
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ protection

    /** Priorité LOW : passe avant les autres systèmes, donc aucune charge de lance n'est perdue. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = null;
        if (e.getDamager() instanceof Player direct) {
            attacker = direct;
        } else if (e.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
            attacker = shooter;
        }
        if (attacker == null) {
            return;
        }
        Set<UUID> set = trusted.get(attacker.getUniqueId());
        if (set != null && set.contains(victim.getUniqueId())) {
            e.setCancelled(true);
            Msg.send(attacker, "<red>Vous ne pouvez pas attaquer les joueurs en confiance !");
        }
    }
}
