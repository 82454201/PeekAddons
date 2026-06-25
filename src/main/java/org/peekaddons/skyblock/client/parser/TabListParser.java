package org.peekaddons.skyblock.client.parser;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.dungeon.DungeonPlayer;
import org.peekaddons.skyblock.client.util.TextUtil;

/**
 * Reads the in-game tab list (player list) to determine each party member's dungeon class.
 *
 * <p>This is the same data source Odin / SkyHanni use: it is real-time, free, and needs no
 * Hypixel API key. The catch (confirmed on the live game): Hypixel does NOT put the class on the
 * player's own tab entry — it renders the party column on <i>decorative</i> tab entries whose
 * profiles are not the players. A party line looks like:
 * <pre>[438] Peek82454201 ✭♲ (Tank XXXIV)</pre>
 * so we read the username and {@code (Class Level)} straight from the display text, and identify the
 * local player by matching that username (not by the entry's profile UUID, which is a fake).
 */
public final class TabListParser {

    /** Captures the {@code (Class Level)} suffix, e.g. {@code (Healer V)} or {@code (Tank XXXIV)}. */
    private static final Pattern CLASS_PATTERN =
            Pattern.compile("\\((Archer|Berserk|Healer|Mage|Tank)\\s+([IVXLCDM]+|\\d+)\\)",
                    Pattern.CASE_INSENSITIVE);

    /** Strips one or more leading bracket tags (catacombs level, rank) before the username. */
    private static final Pattern LEADING_TAGS = Pattern.compile("^(\\[[^\\]]*\\]\\s*)+");

    private TabListParser() {
    }

    /**
     * Snapshots the current tab list and returns every entry from which a dungeon class could be
     * parsed. Non-party entries (stats columns, mobs, the bare player entry) have no class suffix and
     * are skipped.
     */
    public static List<DungeonPlayer> parse() {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener connection = mc.getConnection();
        if (connection == null) {
            return List.of();
        }

        String selfName = mc.player != null ? mc.player.getGameProfile().name() : null;
        List<DungeonPlayer> players = new ArrayList<>();

        for (PlayerInfo info : connection.getOnlinePlayers()) {
            Component display = info.getTabListDisplayName();
            if (display == null) {
                continue;
            }
            String line = TextUtil.clean(display);

            Matcher matcher = CLASS_PATTERN.matcher(line);
            if (!matcher.find()) {
                continue;
            }

            DungeonClass dungeonClass = DungeonClass.fromText(matcher.group(1));
            int level = parseLevel(matcher.group(2));
            String name = extractName(line);
            // Identify ourselves by username in the line — the entry's profile is a Hypixel fake.
            boolean self = selfName != null && !selfName.isEmpty() && line.contains(selfName);
            UUID uuid = UUID.nameUUIDFromBytes(name.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));

            players.add(new DungeonPlayer(uuid, name, dungeonClass, level, self));
        }
        return players;
    }

    /** Convenience: the local player's parsed class, or {@link DungeonClass#UNKNOWN}. */
    public static DungeonClass localClass() {
        for (DungeonPlayer player : parse()) {
            if (player.self()) {
                return player.dungeonClass();
            }
        }
        return DungeonClass.UNKNOWN;
    }

    /** Pulls the username out of a party line, e.g. {@code "[438] Peek82454201 ✭♲ (Tank XXXIV)"} -> {@code "Peek82454201"}. */
    private static String extractName(String line) {
        String stripped = LEADING_TAGS.matcher(line).replaceFirst("").trim();
        int space = stripped.indexOf(' ');
        return space > 0 ? stripped.substring(0, space) : stripped;
    }

    private static int parseLevel(String raw) {
        if (raw == null || raw.isBlank()) {
            return -1;
        }
        if (raw.chars().allMatch(Character::isDigit)) {
            return Integer.parseInt(raw);
        }
        return romanToInt(raw.toUpperCase());
    }

    private static int romanToInt(String roman) {
        int total = 0;
        int prev = 0;
        for (int i = roman.length() - 1; i >= 0; i--) {
            int value = switch (roman.charAt(i)) {
                case 'I' -> 1;
                case 'V' -> 5;
                case 'X' -> 10;
                case 'L' -> 50;
                case 'C' -> 100;
                case 'D' -> 500;
                case 'M' -> 1000;
                default -> 0;
            };
            if (value == 0) {
                return -1;
            }
            total += value < prev ? -value : value;
            prev = value;
        }
        return total;
    }
}
