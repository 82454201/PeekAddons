package org.peekaddons.skyblock.client.dungeon

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.minecraft.network.chat.Component
import org.peekaddons.skyblock.client.SkyblockClient
import org.peekaddons.skyblock.client.util.TextUtil
import java.util.regex.Pattern

/**
 * F7/M7 boss-ability tick timers, modelled on Odin's `TickTimers`: each timer is a count of ticks, started by
 * an exact boss chat line and decremented once per **server** tick until it hits zero (EE2 = 10s from Goldor's
 * "trespass" line, Thunder = 28s from Storm's spawn, PY = the Tank's purple-pillar timing).
 *
 * The decrement is driven by the server (via `ClientPacketListenerMixin`, which calls [onServerTick] on each
 * entity-bundle packet — one per server tick during a fight), so the countdown stays in lockstep with the
 * server even when its TPS dips. The exact chat strings mirror Odin's regexes — verify against a live run if a
 * timer never starts.
 */
object TickTimers {

    const val EE2_TICKS = 200 // 10.0s — Goldor terminals start
    const val THUNDER_TICKS = 560 // 28.0s — Storm spawn -> Thunder Strike
    const val PY_TICKS = 95 // 4.75s — Storm catalyst -> strike lands

    // Ticks remaining; negative = inactive (hidden). Touched only on the client thread (chat + tick).
    private var ee2Ticks = -1
    private var thunderTicks = -1
    private var pyTicks = -1

    // True once the EE2 countdown has run to zero this fight — distinguishes "ended" from "not started yet".
    private var ee2Finished = false

    private val GOLDOR = Pattern.compile("^\\[BOSS] Goldor: Who dares trespass into my domain\\?$")
    private val STORM_SPAWN = Pattern.compile("^\\[BOSS] Storm: Pathetic Maxor, just like expected\\.$")
    private val STORM_PY = Pattern.compile("^\\[BOSS] Storm: (?:ENERGY HEED MY CALL|THUNDER LET ME BE YOUR CATALYST)!$")

    /**
     * Registers the chat (start) listener and the client-tick re-arm. The per-tick decrement is driven
     * separately by [onServerTick] (from the packet mixin). Call once at init.
     */
    @JvmStatic
    fun register() {
        ClientReceiveMessageEvents.GAME.register { message, overlay ->
            if (!overlay) onChat(message)
        }
        // Re-arm everything between fights; timing-uncritical, so the client tick is fine here.
        ClientTickEvents.END_CLIENT_TICK.register { _ ->
            if (!SkyblockClient.dungeon().inBoss()) {
                ee2Ticks = -1
                thunderTicks = -1
                pyTicks = -1
                ee2Finished = false
            }
        }
    }

    private fun onChat(message: Component) {
        val line = TextUtil.clean(message) // case preserved: the PY shout is matched case-sensitively
        when {
            GOLDOR.matcher(line).matches() -> {
                ee2Ticks = EE2_TICKS
                ee2Finished = false
            }
            STORM_SPAWN.matcher(line).matches() -> thunderTicks = THUNDER_TICKS
            STORM_PY.matcher(line).matches() -> pyTicks = PY_TICKS
        }
    }

    /**
     * Advances every active timer by one server tick. Called from `ClientPacketListenerMixin` on each
     * entity-bundle packet (one per server tick during a fight), so the countdowns track the server's clock.
     */
    @JvmStatic
    fun onServerTick() {
        if (!SkyblockClient.dungeon().inBoss()) return // re-arm is handled on the client tick in register()
        if (ee2Ticks >= 0 && --ee2Ticks < 0) ee2Finished = true // just reached zero: run to completion
        if (thunderTicks >= 0) thunderTicks--
        if (pyTicks >= 0) pyTicks--
    }

    /** Ticks left on the Early Enter 2 countdown, or negative when inactive. */
    @JvmStatic fun ee2(): Int = ee2Ticks

    /** Whether the Early Enter 2 countdown has finished this fight (false before it starts and while it runs). */
    @JvmStatic fun ee2Ended(): Boolean = ee2Finished

    /** Ticks left until Storm's Thunder Strike, or negative when inactive. */
    @JvmStatic fun thunder(): Int = thunderTicks

    /** Ticks left on PY (purple-yellow, the Tank's purple-pillar timing), or negative when inactive. */
    @JvmStatic fun py(): Int = pyTicks
}
