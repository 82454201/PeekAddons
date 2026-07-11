package org.peekaddons.skyblock.client.dungeon

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import org.peekaddons.skyblock.client.SkyblockClient
import org.peekaddons.skyblock.client.chat.ChatDispatcher
import java.util.regex.Pattern

/**
 * F7/M7 boss-ability tick timers, modelled on Odin's `TickTimers`: each timer is a count of ticks, started by
 * an exact boss chat line and decremented once per **server** tick until it hits zero. Only PY (the Tank's
 * purple-pillar timing) lives here — it starts on a mid-phase boss shout, which `countdowns.json` can't
 * express. Timers that start on a phase boundary (EE2, Thunder) are data-driven instead — see [Countdowns].
 *
 * The decrement is driven by the server (via `ClientPacketListenerMixin`, which calls [onServerTick] on each
 * entity-bundle packet — one per server tick during a fight), so the countdown stays in lockstep with the
 * server even when its TPS dips. The exact chat strings mirror Odin's regexes — verify against a live run if a
 * timer never starts.
 */
object TickTimers {

    const val PY_TICKS = 95 // 4.75s — Storm catalyst -> strike lands

    // Ticks remaining; negative = inactive (hidden). Touched only on the client thread (chat + tick).
    private var pyTicks = -1

    private val STORM_PY = Pattern.compile("^\\[BOSS] Storm: (?:ENERGY HEED MY CALL|THUNDER LET ME BE YOUR CATALYST)!$")

    /**
     * Registers the chat (start) handler and the client-tick re-arm. The per-tick decrement is driven
     * separately by [onServerTick] (from the packet mixin). Call once at init.
     */
    @JvmStatic
    fun register() {
        // Uses the case-preserved line: the PY shout is matched case-sensitively.
        ChatDispatcher.subscribe { line, _ -> onChat(line) }
        // Re-arm everything between fights; timing-uncritical, so the client tick is fine here.
        ClientTickEvents.END_CLIENT_TICK.register { _ ->
            if (!SkyblockClient.dungeon().inBoss()) {
                pyTicks = -1
            }
        }
    }

    private fun onChat(line: String) {
        if (STORM_PY.matcher(line).matches()) pyTicks = PY_TICKS
    }

    /**
     * Advances every active timer by one server tick. Called from `ClientPacketListenerMixin` on each
     * entity-bundle packet (one per server tick during a fight), so the countdowns track the server's clock.
     */
    @JvmStatic
    fun onServerTick() {
        if (!SkyblockClient.dungeon().inBoss()) return // re-arm is handled on the client tick in register()
        if (pyTicks >= 0) pyTicks--
    }

    /** Ticks left on PY (purple-yellow, the Tank's purple-pillar timing), or negative when inactive. */
    @JvmStatic fun py(): Int = pyTicks
}
