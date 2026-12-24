package fr.bounce.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Système de charges de la lance (Spear).
 *
 * <ul>
 *   <li>X charges au maximum (5 par défaut). Chaque coup en consomme une.</li>
 *   <li>Une charge utilisée revient toute seule après "single-recharge-seconds" (15 s).</li>
 *   <li>Si toutes les charges sont utilisées, la lance est bloquée "full-recharge-seconds" (30 s) :
 *       l'icône de la lance passe en cooldown dans la hotbar et les coups sont annulés.</li>
 * </ul>
 */
public final class SpearManager implements Listener {

    private final BounceCore plugin;

    /** Pour chaque joueur : l'heure (en ms) à laquelle chaque charge utilisée sera de retour. */
    private final Map<UUID, Deque<Long>> used = new HashMap<>();
    /** Pour chaque joueur : l'heure (en ms) jusqu'à laquelle sa lance est bloquée. */
    private final Map<UUID, Long> lockedUntil = new HashMap<>();
    /** Pour chaque joueur : le dernier tick où un coup a été accepté (un coup = une charge). */
    private final Map<UUID, Integer> lastAcceptedTick = new HashMap<>();
    /** Toutes les lances du jeu (bois, pierre, cuivre, fer, or, diamant, netherite). */
    private final List<Material> spears = new ArrayList<>();

    SpearManager(BounceCore plugin) {
        this.plugin = plugin;
        for (Material m : Material.values()) {
            if (!m.isLegacy() && m.name().endsWith("_SPEAR")) {
                spears.add(m);
            }
        }
        if (spears.isEmpty()) {
            plugin.getLogger().warning("Aucune lance trouvée : ce serveur est-il bien en 1.21.11 ?");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p)) {
            return;
        }
        if (!isSpear(p.getInventory().getItemInMainHand().getType())) {
            return;
        }

        UUID id = p.getUniqueId();
        int tick = Bukkit.getCurrentTick();

        // Une même attaque qui touche plusieurs cibles dans le même tick ne coûte qu'une charge.
        Integer last = lastAcceptedTick.get(id);
        if (last != null && last == tick) {
            return;
        }

        FileConfiguration c = plugin.getConfig();
        int max = Math.max(1, c.getInt("spear.max-charges", 5));
        long fullMs = Math.max(1, c.getInt("spear.full-recharge-seconds", 30)) * 1000L;
        long singleMs = Math.max(1, c.getInt("spear.single-recharge-seconds", 15)) * 1000L;
        long now = System.currentTimeMillis();

        // Lance bloquée : le coup est annulé.
        Long lock = lockedUntil.get(id);
        if (lock != null && lock > now) {
            e.setCancelled(true);
            long left = (lock - now + 999) / 1000;
            p.sendActionBar(Msg.parse("<red>Lance en rechargement : <yellow>" + left + "s"));
            return;
        }
        lockedUntil.remove(id);

        // On rend les charges dont le temps est écoulé.
        Deque<Long> q = used.computeIfAbsent(id, k -> new ArrayDeque<>());
        while (!q.isEmpty() && q.peekFirst() <= now) {
            q.pollFirst();
        }

        // On consomme une charge.
        lastAcceptedTick.put(id, tick);
        q.addLast(now + singleMs);

        if (q.size() >= max) {
            // Plus aucune charge : lance bloquée.
            q.clear();
            lockedUntil.put(id, now + fullMs);
            int ticks = (int) (fullMs / 50L);
            applyCooldown(p, ticks);
            p.sendActionBar(Msg.parse("<aqua>Lance <white>: <dark_gray>" + "●".repeat(max)));
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Long l = lockedUntil.get(id);
                if (p.isOnline() && (l == null || l <= System.currentTimeMillis())) {
                    p.sendActionBar(Msg.parse("<green>Lance rechargée !"));
                }
            }, ticks + 1L);
        } else {
            int left = max - q.size();
            p.sendActionBar(Msg.parse("<aqua>Lance <white>: <green>" + "●".repeat(left)
                    + "<dark_gray>" + "●".repeat(max - left)));
        }
    }

    /** Si un joueur se reconnecte pendant le blocage, on réaffiche le cooldown restant. */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        Long lock = lockedUntil.get(id);
        if (lock == null) {
            return;
        }
        long left = lock - System.currentTimeMillis();
        if (left <= 0) {
            lockedUntil.remove(id);
            return;
        }
        // Un tick plus tard, pour que le client soit bien prêt à recevoir le cooldown.
        Bukkit.getScheduler().runTaskLater(plugin, () -> applyCooldown(p, (int) (left / 50L)), 5L);
    }

    private void applyCooldown(Player p, int ticks) {
        for (Material m : spears) {
            p.setCooldown(m, ticks); // c'est ça qui grise l'icône de la lance dans la hotbar
        }
    }

    private static boolean isSpear(Material m) {
        return m.name().endsWith("_SPEAR");
    }
}
