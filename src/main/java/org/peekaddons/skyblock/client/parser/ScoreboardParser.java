package org.peekaddons.skyblock.client.parser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import org.peekaddons.skyblock.client.dungeon.DungeonFloor;
import org.peekaddons.skyblock.client.util.TextUtil;

/**
 * Reads the sidebar scoreboard, which on Hypixel SkyBlock carries the current area, floor and
 * run timer. Each visible line is reconstructed from the scoreboard team prefix/suffix, the same
 * way Hypixel renders it.
 *
 * <p>NOTE: the scoreboard API is one of the more version-sensitive parts of the Minecraft client.
 * This targets the modern {@code listPlayerScores}/{@code DisplaySlot} API; if the build fails
 * here, only the method names in this class need adjusting for the exact 26.1.2 mappings.
 */
public final class ScoreboardParser {

    private ScoreboardParser() {
    }

    /** The cleaned sidebar title (e.g. {@code "SKYBLOCK"}), or empty string if unavailable. */
    public static String title() {
        Objective objective = sidebarObjective();
        if (objective == null) {
            return "";
        }
        return TextUtil.clean(objective.getDisplayName());
    }

    /** All visible sidebar lines, top to bottom, with formatting stripped. */
    public static List<String> lines() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return List.of();
        }
        Scoreboard scoreboard = mc.level.getScoreboard();
        Objective objective = sidebarObjective();
        if (objective == null) {
            return List.of();
        }

        // Scores are ordered by value ascending; the sidebar shows them descending.
        List<PlayerScoreEntry> scores = new ArrayList<>(scoreboard.listPlayerScores(objective));
        scores.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed());

        List<String> result = new ArrayList<>(scores.size());
        for (PlayerScoreEntry score : scores) {
            String owner = score.owner();
            PlayerTeam team = scoreboard.getPlayersTeam(owner);
            String line;
            if (team != null) {
                line = TextUtil.clean(team.getPlayerPrefix())
                        + TextUtil.clean(team.getPlayerSuffix());
            } else {
                line = owner;
            }
            line = TextUtil.stripFormatting(line);
            if (!line.isBlank()) {
                result.add(line);
            }
        }
        return result;
    }

    /** True when the sidebar title identifies a Hypixel SkyBlock server. */
    public static boolean onSkyblock() {
        return title().toUpperCase().contains("SKYBLOCK");
    }

    /** Determines the current floor from the sidebar, scanning all lines for a floor token. */
    public static DungeonFloor currentFloor() {
        for (String line : lines()) {
            DungeonFloor floor = DungeonFloor.fromScoreboard(line);
            if (floor != DungeonFloor.UNKNOWN) {
                return floor;
            }
        }
        return DungeonFloor.UNKNOWN;
    }

    /** True if any sidebar line contains the given text (case-insensitive). */
    public static boolean anyLineContains(String needle) {
        String lower = needle.toLowerCase();
        for (String line : lines()) {
            if (line.toLowerCase().contains(lower)) {
                return true;
            }
        }
        return false;
    }

    private static Objective sidebarObjective() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return null;
        }
        return mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
    }
}
