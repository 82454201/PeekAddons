package org.peekaddons.skyblock.client.util

import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Path
import java.nio.file.Paths

/** Filesystem locations that differ between the game and headless tools. */
object EnvPaths {

    /**
     * Fabric's config directory in a real/dev game. Headless tools (the `dashboardPreview` Gradle task) run
     * without the loader booted, so this falls back to `./run/config` — the same directory the dev client
     * uses, as the preview task's working dir is the repo root.
     */
    @JvmStatic
    fun configDir(): Path = try {
        FabricLoader.getInstance().configDir
    } catch (t: Throwable) {
        Paths.get("run", "config")
    }
}
