package org.peekaddons.skyblock.client.dungeon

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import org.peekaddons.skyblock.client.SkyblockClient
import org.peekaddons.skyblock.client.chat.ChatDispatcher
import org.peekaddons.skyblock.client.data.CountdownsData
import org.slf4j.LoggerFactory
import java.util.Locale
import kotlin.math.roundToInt

private val LOGGER = LoggerFactory.getLogger("skyblock/countdowns")

/**
 * The data-driven countdowns from `countdowns.json`: each entry is a HUD widget whose timer starts when its
 * [CountdownStart] fires and then, like [TickTimers], is decremented once per **server** tick (driven by
 * `ClientPacketListenerMixin`), so the display stays in lockstep with the server even when its TPS dips.
 * A db-block whose `followsCountdown` names an entry here follows the same state for its tint (red while
 * running, green once [Def.finished]).
 *
 * Start points come from the dungeon state machine's phase transitions plus the distinctive opener lines
 * (which re-arm a countdown on wipe restarts, where the re-spoken opener changes no phase). [compile] swaps
 * the defs on `/pa reload`; [org.peekaddons.skyblock.client.gui.hud.Hud] watches [version] and rebuilds its
 * widget list lazily — nothing here touches GUI or Fabric classes at load time, so the headless dashboard
 * preview can reload too.
 */
object Countdowns {

    /** One compiled countdown. `ticksLeft`/`finished` are the live state; both reset on restart. */
    class Def(
        /** The countdowns.json key — the widget's HUD position id, its `/pa hud` name tag, and what a
         *  db-block's `followsCountdown` refers to. */
        @JvmField val id: String,
        /** The `text` label drawn next to the ticking seconds. */
        @JvmField val label: String,
        @JvmField val totalTicks: Int,
        @JvmField val start: CountdownStart,
        /**
         * The `route` gate, as written in the file: when set, the widget shows only while the class's
         * dashboard toggle for that route is on. Kept as a raw token and resolved against routes.json at
         * check time — the routes compile after the countdowns on each reload.
         */
        @JvmField val route: String?,
    ) {
        /** Ticks remaining; negative = inactive (widget hidden, db-block tint at rest). */
        @JvmField var ticksLeft: Int = -1

        /** True once the countdown has run to zero — distinguishes "ended" from "not started yet". */
        @JvmField var finished: Boolean = false
    }

    @Volatile private var defs: List<Def> = emptyList()
    @Volatile private var defsById: Map<String, Def> = emptyMap()
    @Volatile private var compileVersion = 0

    /** Wall-clock deadline of a `/pa dev countdown` test run, or 0 — see [startTest]. */
    @Volatile private var testDeadlineMs = 0L

    /** The compiled countdowns, in file order. */
    @JvmStatic
    fun defs(): List<Def> = defs

    /** The countdown a db-block's `followsCountdown` names, or `null`. */
    @JvmStatic
    fun byId(id: String): Def? = defsById[id]

    /** Bumped on every [compile]; lets the HUD rebuild its widget list only when the data changed. */
    @JvmStatic
    fun version(): Int = compileVersion

    /** Whether a [startTest] run is in progress (widgets bypass their route gate so the test shows anywhere). */
    @JvmStatic
    fun testing(): Boolean = System.currentTimeMillis() < testDeadlineMs

    /** Registers the start listeners and the leave-dungeon reset. Call once at init (not from the preview). */
    @JvmStatic
    fun register() {
        SkyblockClient.dungeon().addListener(object : DungeonState.Listener {
            override fun onPhaseChanged(previous: DungeonPhase, current: DungeonPhase) {
                val start = CountdownStart.fromPhase(current) ?: return
                onStart(start)
            }
        })
        // The distinctive opener lines, fired directly: a wipe restart re-speaks the opener without a phase
        // change (the state machine dedups), and GOLDOR (terminals done) has no phase at all. Double-firing
        // with the phase transition off the same line is harmless — starting is idempotent.
        ChatDispatcher.subscribe { _, lower ->
            if (!SkyblockClient.dungeon().inBoss()) return@subscribe
            when {
                lower.contains(DungeonTriggers.CORE_ENTRANCE_OPENING) -> onStart(CountdownStart.GOLDOR)
                lower.contains(DungeonTriggers.GOLDOR_TERMINALS_START) -> onStart(CountdownStart.TERMINALS)
                lower.contains(DungeonTriggers.STORM_SPAWN) -> onStart(CountdownStart.STORM)
            }
        }
        // Test runs are client-tick driven (server bundles may not flow outside a fight); otherwise, left
        // the dungeon: hide everything. (Within a run, countdowns are short and just run out.)
        ClientTickEvents.END_CLIENT_TICK.register { _ ->
            when {
                testing() -> tickDown()
                !SkyblockClient.dungeon().inDungeon() -> for (def in defs) {
                    def.ticksLeft = -1
                    def.finished = false
                }
            }
        }
    }

    /** (Re)starts every countdown bound to `start`. */
    private fun onStart(start: CountdownStart) {
        for (def in defs) {
            if (def.start == start) {
                def.ticksLeft = def.totalTicks
                def.finished = false
            }
        }
    }

    /**
     * Advances every active countdown by one server tick. Called from `ClientPacketListenerMixin` on each
     * entity-bundle packet (one per server tick), alongside [TickTimers.onServerTick].
     */
    @JvmStatic
    fun onServerTick() {
        if (testing()) return // the test run is client-tick driven in register()
        tickDown()
    }

    private fun tickDown() {
        for (def in defs) {
            if (def.ticksLeft >= 0 && --def.ticksLeft < 0) def.finished = true // ran to zero
        }
    }

    /**
     * `/pa dev countdown`: starts every countdown anywhere for testing — client-tick driven, and the widgets'
     * route gates are bypassed until the longest one has run out. Returns how many were started.
     */
    @JvmStatic
    fun startTest(): Int {
        val current = defs
        var maxTicks = 0
        for (def in current) {
            def.ticksLeft = def.totalTicks
            def.finished = false
            maxTicks = maxOf(maxTicks, def.totalTicks)
        }
        testDeadlineMs = System.currentTimeMillis() + maxTicks * 50L + 1000L
        return current.size
    }

    /** Compiles the parsed `countdowns.json`, dropping (and warning about) invalid entries. */
    @JvmStatic
    fun compile(data: CountdownsData) {
        val compiled = ArrayList<Def>(data.size)
        val index = HashMap<String, Def>(data.size)
        for ((key, entry) in data) {
            val countdown = entry.countdown
            if (countdown == null) {
                LOGGER.warn("countdowns.json '{}' has no \"countdown\" object; dropped", key)
                continue
            }
            val start = CountdownStart.fromName(countdown.startWhen)
            if (start == null) {
                LOGGER.warn(
                    "countdowns.json '{}': unknown startWhen '{}' (see the README phase table); dropped",
                    key, countdown.startWhen,
                )
                continue
            }
            val ticks = ticksOf(countdown.time, countdown.type, key)
            if (ticks <= 0) {
                LOGGER.warn("countdowns.json '{}': time {} is not positive; dropped", key, countdown.time)
                continue
            }
            val def = Def(key, countdown.text ?: key, ticks, start, countdown.route)
            compiled.add(def)
            index[key] = def
        }
        defs = compiled
        defsById = index
        compileVersion++
        LOGGER.info("Compiled {} countdown(s) from countdowns.json", compiled.size)
    }

    /** `time` in server ticks: `type` names its unit — `"seconds"` (default, ×20) or `"tick"` (raw). */
    private fun ticksOf(time: Double, type: String?, key: String): Int =
        when (type?.lowercase(Locale.ROOT) ?: "seconds") {
            "seconds", "secs", "s" -> (time * 20.0).roundToInt()
            "tick", "ticks" -> time.roundToInt()
            else -> {
                LOGGER.warn(
                    "countdowns.json '{}': unknown type '{}' (use \"seconds\" or \"tick\"); assuming seconds",
                    key, type,
                )
                (time * 20.0).roundToInt()
            }
        }
}
