package fr.bounce.core;

import java.util.HashSet;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * Règles de la Phase 1 (actives seulement après /start bouncesmp) :
 * objets désactivés, objets limités, armes et armures non enchantables.
 */
public final class PhaseRules implements Listener {

    private final BounceCore plugin;
    private final PhaseManager phase;

    PhaseRules(BounceCore plugin, PhaseManager phase) {
        this.plugin = plugin;
        this.phase = phase;
    }

    /** Toutes les 2 secondes : retire ce qui dépasse les limites (coffres, shift-clic, etc.). */
    void startTasks() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!active()) {
                return;
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                enforceLimits(p);
            }
        }, 40L, 40L);
    }

    private boolean active() {
        return phase.isStarted() && plugin.getConfig().getBoolean("rules.enabled", true);
    }

    // ------------------------------------------------------------------ objets désactivés / limités

    private Set<Material> bannedItems() {
        Set<Material> set = new HashSet<>();
        for (String s : plugin.getConfig().getStringList("rules.banned-items")) {
            Material m = Material.matchMaterial(s);
            if (m != null) {
                set.add(m);
            } else {
                plugin.getLogger().warning("config.yml : objet inconnu dans rules.banned-items : " + s);
            }
        }
        return set;
    }

    /** Limite d'un objet, ou null s'il n'est pas limité. */
    private Integer limitFor(Material m) {
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("rules.limits");
        if (s == null) {
            return null;
        }
        for (String key : s.getKeys(false)) {
            if (Material.matchMaterial(key) == m) {
                return s.getInt(key);
            }
        }
        return null;
    }

    private static int count(Player p, Material m) {
        int total = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) {
            if (it != null && it.getType() == m) {
                total += it.getAmount();
            }
        }
        return total;
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent e) {
        if (active() && bannedItems().contains(e.getItem().getType())) {
            e.setCancelled(true);
            Msg.send(e.getPlayer(), "<red>Cet objet est désactivé durant cette Phase.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p) || !active()) {
            return;
        }
        ItemStack stack = e.getItem().getItemStack();
        Integer limit = limitFor(stack.getType());
        if (limit != null && count(p, stack.getType()) + stack.getAmount() > limit) {
            e.setCancelled(true);
            p.sendActionBar(Msg.parse("<red>Limite atteinte : <yellow>" + limit + " <red>maximum."));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !active()) {
            return;
        }
        ItemStack result = e.getRecipe().getResult();
        Integer limit = limitFor(result.getType());
        if (limit != null && count(p, result.getType()) + result.getAmount() > limit) {
            e.setCancelled(true);
            p.sendActionBar(Msg.parse("<red>Limite atteinte : <yellow>" + limit + " <red>maximum."));
        }
    }

    private void enforceLimits(Player p) {
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("rules.limits");
        if (s == null) {
            return;
        }
        PlayerInventory inv = p.getInventory();
        for (String key : s.getKeys(false)) {
            Material m = Material.matchMaterial(key);
            if (m == null) {
                continue;
            }
            int excess = count(p, m) - s.getInt(key);
            if (excess <= 0) {
                continue;
            }
            int dropped = 0;
            for (int i = 35; i >= 0 && excess > 0; i--) {
                ItemStack it = inv.getItem(i);
                if (it == null || it.getType() != m) {
                    continue;
                }
                int take = Math.min(excess, it.getAmount());
                if (take == it.getAmount()) {
                    inv.setItem(i, null);
                } else {
                    it.setAmount(it.getAmount() - take);
                }
                excess -= take;
                dropped += take;
            }
            if (dropped > 0) {
                p.getWorld().dropItem(p.getLocation(), new ItemStack(m, dropped), item -> item.setPickupDelay(100));
                p.sendActionBar(Msg.parse("<red>Limite dépassée : l'excédent a été jeté."));
            }
        }
    }

    // ------------------------------------------------------------------ enchantements

    /** Armes de combat et armures. Les lances et les outils (pioche, hache...) restent enchantables. */
    private static boolean noEnchant(Material m) {
        String n = m.name();
        return n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS")
                || n.endsWith("_BOOTS") || n.endsWith("_SWORD")
                || m == Material.BOW || m == Material.CROSSBOW || m == Material.TRIDENT
                || m == Material.MACE || m == Material.TURTLE_HELMET || m == Material.ELYTRA
                || m == Material.SHIELD;
    }

    private boolean blocked(ItemStack item) {
        return item != null && active()
                && plugin.getConfig().getBoolean("rules.restrict-enchants", true)
                && noEnchant(item.getType());
    }

    @EventHandler
    public void onPrepareEnchant(PrepareItemEnchantEvent e) {
        if (blocked(e.getItem())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onEnchant(EnchantItemEvent e) {
        if (blocked(e.getItem())) {
            e.setCancelled(true);
            Msg.send(e.getEnchanter(), "<red>Cet objet ne peut pas être enchanté.");
        }
    }

    /** Enclume : renommer et réparer restent possibles, mais pas ajouter d'enchantements. */
    @EventHandler
    public void onAnvil(PrepareAnvilEvent e) {
        ItemStack first = e.getInventory().getFirstItem();
        ItemStack result = e.getResult();
        if (first == null || result == null || !blocked(first)) {
            return;
        }
        if (!result.getEnchantments().equals(first.getEnchantments())) {
            e.setResult(null);
        }
    }
}
