package fr.bounce.core;

import org.bukkit.Material;

/** Aides pour reconnaître les types d'objets. */
final class Items {

    private Items() {
    }

    static boolean isSpear(Material m) {
        return m.name().endsWith("_SPEAR");
    }

    static boolean isArmor(Material m) {
        String n = m.name();
        return n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE")
                || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS");
    }

    /** Armes de combat (les lances et les outils ne sont PAS comptés). */
    static boolean isWeapon(Material m) {
        return m.name().endsWith("_SWORD") || m == Material.BOW || m == Material.CROSSBOW
                || m == Material.TRIDENT || m == Material.MACE;
    }

    static boolean isNetheriteArmor(Material m) {
        return m.name().startsWith("NETHERITE_") && isArmor(m);
    }
}
