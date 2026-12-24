package fr.bounce.core;

import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.ItemStack;

/** Bloque l'enchantement des objets interdits (règle de phase + réglages Netherite/Mace). */
public final class EnchantListener implements Listener {

    private final BounceCore plugin;

    EnchantListener(BounceCore plugin) {
        this.plugin = plugin;
    }

    private boolean blocked(ItemStack item) {
        if (item == null) {
            return false;
        }
        Material t = item.getType();

        boolean phaseRule = plugin.phaseActive()
                && plugin.getConfig().getBoolean("phase.rules.restrict-enchants", true)
                && (Items.isArmor(t) || Items.isWeapon(t));
        boolean netherite = Items.isNetheriteArmor(t) && !plugin.getConfig().getBoolean("netherite.enchants", true);
        boolean mace = t == Material.MACE && !plugin.getConfig().getBoolean("mace.enchants", true);

        return phaseRule || netherite || mace;
    }

    /** Table d'enchantement : aucune proposition. */
    @EventHandler
    public void onPrepare(PrepareItemEnchantEvent e) {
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

    /** Enclume : on autorise renommer/réparer, mais pas ajouter d'enchantements. */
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
