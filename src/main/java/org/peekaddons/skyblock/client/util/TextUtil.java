package org.peekaddons.skyblock.client.util;

import java.util.regex.Pattern;

import net.minecraft.network.chat.Component;

/** Small helpers for turning Minecraft {@link Component}s into clean, matchable strings. */
public final class TextUtil {

    /** Matches legacy section-sign formatting codes (e.g. {@code §a}, §l) and Bedrock-style {@code &} codes. */
    private static final Pattern FORMATTING = Pattern.compile("[§&][0-9a-fk-orA-FK-OR]");

    private TextUtil() {
    }

    /** Flattens a component to a string and removes any leftover color/format codes. */
    public static String clean(Component component) {
        if (component == null) {
            return "";
        }
        return stripFormatting(component.getString());
    }

    public static String stripFormatting(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        return FORMATTING.matcher(input).replaceAll("").trim();
    }
}
