package org.peekaddons.skyblock.client.parser;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mojang.authlib.GameProfile;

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
 * Hypixel API key. In a dungeon, each member's tab entry looks roughly like:
 * <pre>[MVP+] Username (Mage 50)</pre>
 * so we extract the trailing {@code (Class Level)} segment.
 *
 * <p>NOTE: the exact tab format should be verified against the live game; the regex below is
 * deliberately tolerant (case-insensitive, accepts roman or arabic levels) so small format
 * differences do not break detection.
 */
public final class TabListParser {

    /** Captures the {@code (Class Level)} suffix, e.g. {@code (Healer V)} or {@code (Healer 50)}. */
    private static final Pattern CLASS_PATTERN =
            Pattern.compile("\\((Archer|Berserk|Healer|Mage|Tank)\\s+([IVXLCDM]+|\\d+)\\)",
                    Pattern.CASE_INSENSITIVE);

    private TabListParser() {
    }

    /**
     * Snapshots the current tab list and returns every entry from which a dungeon class could be
     * parsed. Players with no class suffix (e.g. in a normal lobby) are skipped.
     */
    public static List<DungeonPlayer> parse() {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener connection = mc.getConnection();
        if (connection == null) {
            return List.of();
        }

        UUID selfId = mc.player != null ? mc.player.getUUID() : null;
        List<DungeonPlayer> players = new ArrayList<>();

        for (PlayerInfo info : connection.getOnlinePlayers()) {
            Component display = info.getTabListDisplayName();
            String line = TextUtil.clean(display);
            if (line.isEmpty()) {
                continue;
            }

            Matcher matcher = CLASS_PATTERN.matcher(line);
            if (!matcher.find()) {
                continue;
            }

            DungeonClass dungeonClass = DungeonClass.fromText(matcher.group(1));
            int level = parseLevel(matcher.group(2));

            GameProfile profile = info.getProfile();
            UUID uuid = profile.id();
            String name = cleanName(profile.name());

            players.add(new DungeonPlayer(uuid, name, dungeonClass, level, uuid.equals(selfId)));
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

    private static String cleanName(String name) {
        return name == null ? "" : TextUtil.stripFormatting(name);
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
