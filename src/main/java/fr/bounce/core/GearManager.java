package fr.bounce.core;

import java.util.Map;

import io.papermc.paper.event.player.PlayerArmorChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.Vector;

/** Armure en Netherite et Mace : activation, craft, protection, recul, dégâts, Wind Burst. */
public final class GearManager implements Listener {

    /** Résistance au recul d'une pièce de Netherite en vanilla. */
    private static final double VANILLA_KB = 0.1;

    private final BounceCore plugin;
    private final NamespacedKey kbKey;

    GearManager(BounceCore plugin) {
        this.plugin = plugin;
        this.kbKey = new NamespacedKey(plugin, "netherite_kb");
    }

    private FileConfiguration cfg() {
        return plugin.getConfig();
    }

    void startTasks() {
        // Chaque seconde : applique les réglages Netherite à tous les joueurs
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                enforceNetherite(p);
                applyKnockback(p);
            }
        }, 20L, 20L);
    }

    // ------------------------------------------------------------------ armure Netherite

    private int netheriteCount(Player p) {
        int n = 0;
        for (ItemStack it : p.getInventory().getArmorContents()) {
            if (it != null && Items.isNetheriteArmor(it.getType())) {
                n++;
            }
        }
        return n;
    }

    /** Retire les pièces en trop (ou toutes si l'armure Netherite est désactivée). */
    private void enforceNetherite(Player p) {
        boolean enabled = cfg().getBoolean("netherite.enabled", true);
        int max = cfg().getInt("netherite.max-pieces", 1);
        PlayerInventory inv = p.getInventory();
        ItemStack[] armor = inv.getArmorContents(); // 0 = bottes ... 3 = casque
        int count = 0;
        boolean changed = false;

        for (int i = armor.length - 1; i >= 0; i--) { // le casque est gardé en priorité
            ItemStack it = armor[i];
            if (it == null || !Items.isNetheriteArmor(it.getType())) {
                continue;
            }
            count++;
            if (!enabled || count > max) {
                count--;
                armor[i] = null;
                changed = true;
                Map<Integer, ItemStack> left = inv.addItem(it);
                for (ItemStack rest : left.values()) {
                    p.getWorld().dropItemNaturally(p.getLocation(), rest);
                }
                if (!enabled) {
                    Msg.send(p, "<red>L'armure en Netherite est désactivée.");
                } else {
                    Msg.send(p, "<red>Vous ne pouvez porter que <yellow>" + max
                            + " <red>pièce(s) en Netherite.");
                }
            }
        }
        if (changed) {
            inv.setArmorContents(armor);
        }
    }

    @EventHandler
    public void onArmorChange(PlayerArmorChangeEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            enforceNetherite(p);
            applyKnockback(p);
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            enforceNetherite(p);
            applyKnockback(p);
        });
    }

    /** Ajuste la résistance au recul pour que chaque pièce vale la valeur configurée. */
    private void applyKnockback(Player p) {
        AttributeInstance attr = p.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (attr == null) {
            return;
        }
        double perPiece = cfg().getDouble("netherite.knockback-resistance-per-piece", VANILLA_KB);
        double delta = (perPiece - VANILLA_KB) * netheriteCount(p);

        AttributeModifier current = attr.getModifier(kbKey);
        if (Math.abs(delta) < 1.0E-9) {
            if (current != null) {
                attr.removeModifier(kbKey);
            }
            return;
        }
        if (current == null || Math.abs(current.getAmount() - delta) > 1.0E-9) {
            if (current != null) {
                attr.removeModifier(kbKey);
            }
            attr.addModifier(new AttributeModifier(kbKey, delta,
                    AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
        }
    }

    /** Protection supplémentaire (ou réduite) par pièce de Netherite. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamaged(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) {
            return;
        }
        DamageCause cause = e.getCause();
        if (cause == DamageCause.VOID || cause == DamageCause.SUICIDE || cause == DamageCause.STARVATION) {
            return;
        }
        double pct = cfg().getDouble("netherite.protection-percent-per-piece", 0.0);
        int pieces = netheriteCount(p);
        if (pct == 0.0 || pieces == 0) {
            return;
        }
        double factor = Math.max(0.0, 1.0 - pieces * pct / 100.0);
        e.setDamage(e.getDamage() * factor);
    }

    // ------------------------------------------------------------------ craft

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent e) {
        ItemStack result = e.getInventory().getResult();
        if (result != null && result.getType() == Material.MACE && !cfg().getBoolean("mace.craftable", false)) {
            e.getInventory().setResult(null);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        ItemStack result = e.getRecipe().getResult();
        if (result.getType() == Material.MACE && !cfg().getBoolean("mace.craftable", false)) {
            e.setCancelled(true);
        }
    }

    /** L'armure en Netherite se fabrique à l'établi de forge : on bloque le résultat. */
    @EventHandler
    public void onPrepareSmithing(PrepareSmithingEvent e) {
        ItemStack result = e.getResult();
        if (result != null && Items.isNetheriteArmor(result.getType())
                && !cfg().getBoolean("netherite.craftable", false)) {
            e.setResult(null);
        }
    }

    // ------------------------------------------------------------------ mace

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMaceHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p)) {
            return;
        }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType() != Material.MACE) {
            return;
        }

        if (!cfg().getBoolean("mace.enabled", true)) {
            e.setCancelled(true);
            p.sendActionBar(Msg.parse("<red>La Mace est désactivée."));
            return;
        }

        double dmg = cfg().getDouble("mace.damage-multiplier", 1.0);
        if (dmg != 1.0) {
            e.setDamage(e.getDamage() * dmg);
        }

        // Wind Burst : on modifie la hauteur du rebond juste après le coup
        double height = cfg().getDouble("mace.wind-burst-height-multiplier", 1.0);
        if (height != 1.0 && hand.containsEnchantment(Enchantment.WIND_BURST) && p.getFallDistance() > 1.5f) {
            // La hauteur d'un saut est proportionnelle au carré de la vitesse verticale :
            // on multiplie donc la vitesse par la racine du facteur de hauteur.
            double speedFactor = Math.sqrt(Math.max(0.0, height));
            Bukkit.getScheduler().runTask(plugin, () -> {
                Vector v = p.getVelocity();
                if (v.getY() > 0) {
                    v.setY(v.getY() * speedFactor);
                    p.setVelocity(v);
                }
            });
        }
    }
}
