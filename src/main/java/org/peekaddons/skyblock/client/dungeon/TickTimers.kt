package org.peekaddons.skyblock.client.dungeon

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import org.peekaddons.skyblock.client.SkyblockClient
import org.peekaddons.skyblock.client.chat.ChatDispatcher
import java.util.regex.Pattern

/**
 * F7/M7 boss-ability tick timers, modelled on Odin's `TickTimers` module: each timer is a count of server
 * ticks, armed by an exact boss chat line (a regex over the cleaned, case-preserved line) and decremented
 * once per **server** tick (`ClientPacketListenerMixin` → [onServerTick]), so it stays in lockstep with
 * the server even when its TPS dips.
 *
 * This is the code-level BACKEND counterpart of the data-driven [Countdowns]: nothing here draws a
 * widget — game logic queries a timer's live state ([byId]/[remaining]) or defines new ones ([define])
 * for exact ability timings the JSON layer doesn't model. The bundled [PY] timer mirrors Odin's: 95
 * ticks from Storm's catalyst shout to the lightning strike landing.
 *
 * State is touched only on the client thread (chat + tick events). Timers re-arm automatically: leaving
 * the boss fight deactivates every timer, and a re-spoken trigger line simply restarts its own.
 */
object TickTimers {

    /** One tick timer: live state is [ticksLeft] (negative = inactive) plus a [startCount] generation. */
    class Timer internal constructor(
        @JvmField val id: String,
        @JvmField val totalTicks: Int,
        internal val trigger: Pattern,
    ) {
        /** Ticks remaining; negative while inactive. */
        @JvmField var ticksLeft: Int = -1

        /**
         * Server ticks since the last (re)start — unlike [ticksLeft] it keeps counting past expiry, so
         * "N seconds after the ability lands" anchors (a callout's `afterTimer`) can be measured. -1
         * until first armed, and again after the leave-fight reset.
         */
        @JvmField var elapsedTicks: Int = -1

        /** Bumped on every (re)start — a monotonic generation for once-per-start latches. */
        @JvmField var startCount: Int = 0

        fun running(): Boolean = ticksLeft >= 0

        /** Seconds remaining (0 when inactive). */
        fun secondsLeft(): Float = if (ticksLeft < 0) 0.0f else ticksLeft / 20.0f

        internal fun restart() {
            ticksLeft = totalTicks
            elapsedTicks = 0
            startCount++
        }
    }

    /** PY (purple-yellow): Storm's catalyst shout → the strike lands. Regex and 95 ticks mirror Odin. */
    @JvmField
    val PY: Timer = Timer(
        "py", 95,
        Pattern.compile("^\\[BOSS] Storm: (?:ENERGY HEED MY CALL|THUNDER LET ME BE YOUR CATALYST)!$"),
    )

    /** Thunder: Storm's spawn line → the Thunder Strike lands, 28s (560 ticks). */
    @JvmField
    val THUNDER: Timer = Timer(
        "thunder", 560,
        Pattern.compile("^\\[BOSS] Storm: Pathetic Maxor, just like expected\\.$"),
    )

    private val timers = linkedMapOf(PY.id to PY, THUNDER.id to THUNDER)

    /** The timer with the given id, or `null`. */
    @JvmStatic
    fun byId(id: String): Timer? = timers[id]

    /** Ticks left on the timer with the given id; negative when inactive or unknown. */
    @JvmStatic
    fun remaining(id: String): Int = timers[id]?.ticksLeft ?: -1

    /**
     * Defines (or replaces) a timer. [pattern] must match the WHOLE cleaned, case-preserved chat line —
     * ability shouts are ALL-CAPS twins of ordinary dialogue, so keep patterns case-sensitive and
     * anchored, like [PY]'s.
     */
    @JvmStatic
    fun define(id: String, ticks: Int, pattern: Pattern): Timer {
        val timer = Timer(id, ticks, pattern)
        timers[id] = timer
        return timer
    }

    /** Registers the chat (start) handler and the leave-fight re-arm. Call once at init. */
    @JvmStatic
    fun register() {
        // Uses the case-preserved line: the ability shouts are matched case-sensitively.
        ChatDispatcher.subscribe { line, _ -> onChat(line) }
        // Re-arm everything between fights; timing-uncritical, so the client tick is fine here.
        ClientTickEvents.END_CLIENT_TICK.register { _ ->
            if (!SkyblockClient.dungeon().inBoss()) {
                for (timer in timers.values) {
                    timer.ticksLeft = -1
                    timer.elapsedTicks = -1
                }
            }
        }
    }

    private fun onChat(line: String) {
        for (timer in timers.values) {
            if (timer.trigger.matcher(line).matches()) timer.restart()
        }
    }

    /**
     * Advances every active timer by one server tick. Called from `ClientPacketListenerMixin` on each
     * entity-bundle packet (one per server tick during a fight), alongside [Countdowns.onServerTick].
     */
    @JvmStatic
    fun onServerTick() {
        if (!SkyblockClient.dungeon().inBoss()) return // re-arm is handled on the client tick in register()
        for (timer in timers.values) {
            if (timer.ticksLeft >= 0) timer.ticksLeft--
            if (timer.elapsedTicks >= 0) timer.elapsedTicks++
        }
    }
}
