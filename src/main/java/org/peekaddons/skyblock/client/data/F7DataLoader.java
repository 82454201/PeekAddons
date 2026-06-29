package org.peekaddons.skyblock.client.data;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.waypoint.Waypoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads the F7 boss data from per-class JSON files and exposes the converters that turn the raw POJOs
 * ({@link F7Data}) into the engine's runtime types (icons, {@link Component} trigger text, {@link AABB}
 * boxes, block lists).
 *
 * <p>Each class's file lives in {@code config/peekaddons/<class>.json}, seeded on first run from the
 * bundled default at {@code assets/skyblock/data/<class>.json}. {@link #reload()} re-reads them live
 * (wired to {@code /pa reload}).
 */
public final class F7DataLoader {

    private F7DataLoader() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("skyblock/data");
    private static final Gson GSON = new Gson();

    private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("peekaddons");
    private static final String RESOURCE_BASE = "/assets/skyblock/data/";

    /** The per-class data files (filename = lowercased class name). */
    private static final Map<DungeonClass, String> FILES = Map.of(
            DungeonClass.ARCHER, "archer.json",
            DungeonClass.BERSERK, "berserk.json",
            DungeonClass.HEALER, "healer.json",
            DungeonClass.MAGE, "mage.json",
            DungeonClass.TANK, "tank.json");

    /** Named sprite registry referenced by {@code "icon"} in the JSON (raw texture paths stay here). */
    private static final Map<String, Waypoint.Icon> ICONS = Map.of(
            "JUMP_BOOST", new Waypoint.Icon(Identifier.parse("minecraft:textures/mob_effect/jump_boost.png"), 18),
            "BLAZE_ROD", new Waypoint.Icon(Identifier.parse("minecraft:textures/item/blaze_rod.png"), 16),
            "HASTE", new Waypoint.Icon(Identifier.parse("minecraft:textures/mob_effect/haste.png"), 18));

    /** Seeds (first run) and loads every class file. Call once at startup. */
    public static void init() {
        reload();
    }

    /** Re-reads every class file from the config dir (seeding any that are missing). */
    public static void reload() {
        Map<DungeonClass, F7Data.ClassData> loaded = new EnumMap<>(DungeonClass.class);
        for (Map.Entry<DungeonClass, String> entry : FILES.entrySet()) {
            loaded.put(entry.getKey(), loadClass(entry.getValue()));
        }
        F7Data.set(loaded);
        LOGGER.info("Loaded F7 data for {} classes from {}", loaded.size(), DIR);
    }

    private static F7Data.ClassData loadClass(String fileName) {
        try {
            Files.createDirectories(DIR);
            Path file = DIR.resolve(fileName);
            if (!Files.exists(file)) {
                seed(fileName, file);
            }
            if (Files.exists(file)) {
                try (Reader reader = Files.newBufferedReader(file)) {
                    F7Data.ClassData data = GSON.fromJson(reader, F7Data.ClassData.class);
                    if (data != null) {
                        return data;
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Failed to load F7 data file {}, using empty", fileName, e);
        }
        return new F7Data.ClassData();
    }

    /** Copies the bundled default for {@code fileName} to {@code dest} (no-op if the resource is missing). */
    private static void seed(String fileName, Path dest) throws IOException {
        try (InputStream in = F7DataLoader.class.getResourceAsStream(RESOURCE_BASE + fileName)) {
            if (in != null) {
                Files.copy(in, dest);
            }
        }
    }

    // --- converters: POJO -> runtime types ------------------------------------------------------

    /** The sprite for an icon registry name, or {@code null} if the name is null/unknown. */
    public static Waypoint.Icon icon(String name) {
        if (name == null) {
            return null;
        }
        Waypoint.Icon found = ICONS.get(name);
        if (found == null) {
            LOGGER.warn("Unknown icon name '{}' in F7 data", name);
        }
        return found;
    }

    /** A {@link Waypoint.Trigger} from its POJO, or {@code null}. */
    public static Waypoint.Trigger trigger(F7Data.TriggerData data) {
        if (data == null) {
            return null;
        }
        return new Waypoint.Trigger(message(data), data.global);
    }

    /** Builds the styled trigger message from its {@code parts}. */
    private static Component message(F7Data.TriggerData data) {
        MutableComponent message = Component.empty();
        for (F7Data.PartData part : data.parts) {
            MutableComponent run = Component.literal(part.text == null ? "" : part.text);
            List<ChatFormatting> styles = new ArrayList<>(2);
            if (part.color != null) {
                ChatFormatting color = ChatFormatting.getByName(part.color);
                if (color != null) {
                    styles.add(color);
                } else {
                    LOGGER.warn("Unknown color '{}' in F7 data trigger", part.color);
                }
            }
            if (part.bold) {
                styles.add(ChatFormatting.BOLD);
            }
            if (!styles.isEmpty()) {
                run.withStyle(styles.toArray(new ChatFormatting[0]));
            }
            message.append(run);
        }
        return message;
    }

    /** A block position from a 3-int array. */
    public static BlockPos pos(int[] xyz) {
        return new BlockPos(xyz[0], xyz[1], xyz[2]);
    }

    /** A path (list of block positions) from a list of 3-int arrays. */
    public static List<BlockPos> path(List<int[]> path) {
        if (path == null || path.isEmpty()) {
            return List.of();
        }
        List<BlockPos> out = new ArrayList<>(path.size());
        for (int[] point : path) {
            out.add(pos(point));
        }
        return out;
    }

    /** An {@link AABB} enclosing both inclusive block corners of {@code box}. */
    public static AABB aabb(F7Data.BoxData box) {
        int[] f = box.from;
        int[] t = box.to;
        return new AABB(
                Math.min(f[0], t[0]), Math.min(f[1], t[1]), Math.min(f[2], t[2]),
                Math.max(f[0], t[0]) + 1.0, Math.max(f[1], t[1]) + 1.0, Math.max(f[2], t[2]) + 1.0);
    }

    /** Every block position inside the inclusive box. */
    public static List<BlockPos> boxBlocks(F7Data.BoxData box) {
        int[] f = box.from;
        int[] t = box.to;
        List<BlockPos> blocks = new ArrayList<>();
        for (int x = Math.min(f[0], t[0]); x <= Math.max(f[0], t[0]); x++) {
            for (int y = Math.min(f[1], t[1]); y <= Math.max(f[1], t[1]); y++) {
                for (int z = Math.min(f[2], t[2]); z <= Math.max(f[2], t[2]); z++) {
                    blocks.add(new BlockPos(x, y, z));
                }
            }
        }
        return blocks;
    }
}
