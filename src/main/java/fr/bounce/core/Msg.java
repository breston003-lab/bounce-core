package fr.bounce.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;

/** Petits outils pour écrire des messages colorés (format MiniMessage). */
public final class Msg {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    public static final String PREFIX = "<dark_aqua><bold>Bounce C.O.R.E</bold> <dark_gray>» <reset>";

    private Msg() {
    }

    public static Component parse(String text, TagResolver... resolvers) {
        return MM.deserialize(text, resolvers);
    }

    /** Envoie un message préfixé. */
    public static void send(CommandSender to, String text, TagResolver... resolvers) {
        to.sendMessage(MM.deserialize(PREFIX + text, resolvers));
    }
}
