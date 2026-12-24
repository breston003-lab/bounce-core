package fr.bounce.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.FileConfiguration;

/** /config bouncecore [option] [valeur] : modifier les réglages en jeu. */
public final class ConfigCommand implements TabExecutor {

    private record Key(String description, Class<?> type) {
    }

    private static final Map<String, Key> KEYS = new LinkedHashMap<>();

    static {
        KEYS.put("phase.current", new Key("Phase du serveur (0 = pas lancée, 1 = Phase 1)", Integer.class));
        KEYS.put("phase.rules.restrict-enchants", new Key("Armes et armures non enchantables", Boolean.class));
        KEYS.put("spear.max-charges", new Key("Nombre de charges de la lance", Integer.class));
        KEYS.put("spear.full-recharge-seconds", new Key("Recharge si toutes les charges sont utilisées (s)", Integer.class));
        KEYS.put("spear.single-recharge-seconds", new Key("Recharge d'une charge seule (s)", Integer.class));
        KEYS.put("netherite.enabled", new Key("Armure en Netherite activée", Boolean.class));
        KEYS.put("netherite.max-pieces", new Key("Pièces de Netherite portables", Integer.class));
        KEYS.put("netherite.craftable", new Key("Armure en Netherite fabricable", Boolean.class));
        KEYS.put("netherite.enchants", new Key("Armure en Netherite enchantable", Boolean.class));
        KEYS.put("netherite.knockback-resistance-per-piece", new Key("Résistance au recul par pièce (vanilla 0.1)", Double.class));
        KEYS.put("netherite.protection-percent-per-piece", new Key("Réduction de dégâts en % par pièce", Double.class));
        KEYS.put("mace.enabled", new Key("Mace activée", Boolean.class));
        KEYS.put("mace.craftable", new Key("Mace fabricable", Boolean.class));
        KEYS.put("mace.enchants", new Key("Mace enchantable", Boolean.class));
        KEYS.put("mace.damage-multiplier", new Key("Multiplicateur de dégâts de la Mace", Double.class));
        KEYS.put("mace.wind-burst-height-multiplier", new Key("Multiplicateur de hauteur du Wind Burst", Double.class));
    }

    private final BounceCore plugin;

    ConfigCommand(BounceCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0 || !args[0].equalsIgnoreCase("bouncecore")) {
            Msg.send(sender, "<red>Utilisation : /config bouncecore [option] [valeur]");
            return true;
        }
        FileConfiguration c = plugin.getConfig();

        // /config bouncecore -> liste
        if (args.length == 1) {
            Msg.send(sender, "<aqua>Réglages <gray>(/config bouncecore [option] [valeur], ou <white>reload<gray>) :");
            for (Map.Entry<String, Key> en : KEYS.entrySet()) {
                sender.sendMessage(Msg.parse("<gray>• <white><opt> <dark_gray>= <yellow><value> <dark_gray>- <gray><desc>",
                        Placeholder.unparsed("opt", en.getKey()),
                        Placeholder.unparsed("value", String.valueOf(c.get(en.getKey()))),
                        Placeholder.unparsed("desc", en.getValue().description())));
            }
            return true;
        }

        if (args[1].equalsIgnoreCase("reload")) {
            plugin.reloadConfig();
            Msg.send(sender, "<green>Configuration rechargée.");
            return true;
        }

        Key key = KEYS.get(args[1]);
        if (key == null) {
            Msg.send(sender, "<red>Option inconnue : <opt>", Placeholder.unparsed("opt", args[1]));
            return true;
        }

        // /config bouncecore <option> -> affiche la valeur
        if (args.length == 2) {
            Msg.send(sender, "<white><opt> <dark_gray>= <yellow><value> <dark_gray>(<desc>)",
                    Placeholder.unparsed("opt", args[1]),
                    Placeholder.unparsed("value", String.valueOf(c.get(args[1]))),
                    Placeholder.unparsed("desc", key.description()));
            return true;
        }

        // /config bouncecore <option> <valeur> -> modifie
        String raw = args[2];
        Object value;
        try {
            if (key.type() == Boolean.class) {
                if (!raw.equalsIgnoreCase("true") && !raw.equalsIgnoreCase("false")) {
                    throw new NumberFormatException();
                }
                value = Boolean.parseBoolean(raw);
            } else if (key.type() == Integer.class) {
                value = Integer.parseInt(raw);
            } else {
                value = Double.parseDouble(raw.replace(',', '.'));
            }
        } catch (NumberFormatException ex) {
            Msg.send(sender, "<red>Valeur invalide pour <opt> <gray>(attendu : <type>)",
                    Placeholder.unparsed("opt", args[1]),
                    Placeholder.unparsed("type", key.type() == Boolean.class ? "true/false"
                            : key.type() == Integer.class ? "nombre entier" : "nombre décimal"));
            return true;
        }

        c.set(args[1], value);
        plugin.saveConfig();
        Msg.send(sender, "<green><opt> <gray>est maintenant <yellow><value>",
                Placeholder.unparsed("opt", args[1]),
                Placeholder.unparsed("value", String.valueOf(value)));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.add("bouncecore");
        } else if (args.length == 2) {
            out.add("reload");
            out.addAll(KEYS.keySet());
        } else if (args.length == 3) {
            Key key = KEYS.get(args[1]);
            if (key != null && key.type() == Boolean.class) {
                out.add("true");
                out.add("false");
            }
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
