package org.peekaddons.skyblock.client.util

import com.google.gson.Gson
import com.google.gson.GsonBuilder

/** Shared Gson instances (thread-safe), so each writer doesn't build its own. */
object Json {

    /** Pretty-printing Gson used for every human-editable file the mod writes (configs, presets). */
    @JvmField
    val PRETTY: Gson = GsonBuilder().setPrettyPrinting().create()
}
