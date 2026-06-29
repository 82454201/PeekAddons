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
import java.util.function.Supplier;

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

    /** The Guide widget's editable text content. */
    private static final String GUIDE_FILE = "guide.json";
    private static volatile GuideData guide = new GuideData();

    /** Named sprite registry referenced by {@code "icon"} in the JSON (raw texture paths stay here). */
    private static final Map<String, Waypoint.Icon> ICONS = Map.of(
            "JUMP_BOOST", new Waypoint.Icon(Identifier.parse("minecraft:textures/mob_effect/jump_boost.png"), 18),
            "BLAZE_ROD", new Waypoint.Icon(Identifier.parse("minecraft:textures/item/blaze_rod.png"), 16),
            "HASTE", new Waypoint.Icon(Identifier.parse("minecraft:textures/mob_effect/haste.png"), 18));

    /** Seeds (first run) and loads every class file. Call once at startup. */
    public static void init() {
        reload();
    }

    /**
     * Re-reads every class file and the guide file from the config dir. Any file that's <b>missing</b> is
     * first auto-seeded from its bundled default, so newly-added data files appear on the next reload
     * without a manual copy. (Existing files are left as-is — your edits are never overwritten.)
     */
    public static void reload() {
        seededThisReload = 0;
        Map<DungeonClass, F7Data.ClassData> loaded = new EnumMap<>(DungeonClass.class);
        for (Map.Entry<DungeonClass, String> entry : FILES.entrySet()) {
            loaded.put(entry.getKey(), load(entry.getValue(), F7Data.ClassData.class, F7Data.ClassData::new));
        }
        F7Data.set(loaded);
        guide = load(GUIDE_FILE, GuideData.class, GuideData::new);
        LOGGER.info("Loaded F7 data ({} classes) + guide texts from {} ({} file(s) auto-seeded)",
                loaded.size(), DIR, seededThisReload);
    }

    /** How many config files were auto-seeded from defaults during the most recent {@link #reload()}. */
    public static int lastSeededCount() {
        return seededThisReload;
    }

    private static int seededThisReload = 0;

    /** The loaded Guide widget text content. */
    public static GuideData guide() {
        return guide;
    }

    /** A trigger message ({@code guide.json} {@code triggerMessages}) as a Component, or {@code fallback}. */
    public static Component triggerMessage(String key, String fallback) {
        return lookup(guide.triggerMessages, key, fallback);
    }

    /** A timed message ({@code guide.json} {@code timedMessages}) as a Component, or {@code fallback}. */
    public static Component timedMessage(String key, String fallback) {
        return lookup(guide.timedMessages, key, fallback);
    }

    private static Component lookup(Map<String, List<F7Data.PartData>> messages, String key, String fallback) {
        List<F7Data.PartData> parts = messages.get(key);
        return parts != null ? component(parts) : Component.literal(fallback);
    }

    /** Loads {@code fileName} (seeding it from the bundled default if missing), or returns {@code fallback}. */
    private static <T> T load(String fileName, Class<T> type, Supplier<T> fallback) {
        try {
            Files.createDirectories(DIR);
            Path file = DIR.resolve(fileName);
            if (!Files.exists(file)) {
                seed(fileName, file);
            }
            if (Files.exists(file)) {
                try (Reader reader = Files.newBufferedReader(file)) {
                    T data = GSON.fromJson(reader, type);
                    if (data != null) {
                        return data;
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Failed to load data file {}, using default", fileName, e);
        }
        return fallback.get();
    }

    /** Copies the bundled default for {@code fileName} to {@code dest} (no-op if the resource is missing). */
    private static void seed(String fileName, Path dest) throws IOException {
        try (InputStream in = F7DataLoader.class.getResourceAsStream(RESOURCE_BASE + fileName)) {
            if (in != null) {
                Files.copy(in, dest);
                seededThisReload++;
                LOGGER.info("Auto-seeded {} from its bundled default", fileName);
            } else {
                LOGGER.warn("No bundled default resource for {}", fileName);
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

    /**
     * A {@link Waypoint.Trigger} from its POJO, or {@code null}. The message comes from the {@code message}
     * key (a {@code guide.json} trigger message) when set, else from inline {@code parts}.
     */
    public static Waypoint.Trigger trigger(F7Data.TriggerData data) {
        if (data == null) {
            return null;
        }
        Component message = data.message != null
                ? triggerMessage(data.message, data.message)
                : component(data.parts);
        return new Waypoint.Trigger(message, data.global);
    }

    /** Builds a styled {@link Component} from a list of {@link F7Data.PartData} runs. */
    public static Component component(List<F7Data.PartData> parts) {
        MutableComponent message = Component.empty();
        if (parts == null) {
            return message;
        }
        for (F7Data.PartData part : parts) {
            MutableComponent run = Component.literal(part.text == null ? "" : part.text);
            List<ChatFormatting> styles = new ArrayList<>(2);
            if (part.color != null) {
                ChatFormatting color = ChatFormatting.getByName(part.color);
                if (color != null) {
                    styles.add(color);
                } else {
                    LOGGER.warn("Unknown color '{}' in F7 guide data", part.color);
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
