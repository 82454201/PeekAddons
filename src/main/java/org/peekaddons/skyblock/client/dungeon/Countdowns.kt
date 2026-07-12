package org.peekaddons.skyblock.client.dungeon

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import org.peekaddons.skyblock.client.SkyblockClient
import org.peekaddons.skyblock.client.chat.ChatDispatcher
import org.slf4j.LoggerFactory
import kotlin.math.roundToInt

private val LOGGER = LoggerFactory.getLogger("skyblock/countdowns")

/**
 * The route-declared HUD countdowns: a route file puts `"countdown": <seconds>` on one of its spots
 * (starting when the route's phase opens) or blockTriggers (starting when the watched block turns to air), and
 * [RouteData.compileRoutes][org.peekaddons.skyblock.client.data.RouteData] registers it here via
 * [addRouteCountdown] on every (re)load. Each def is a HUD widget, decremented once per **server** tick
 * (driven by `ClientPacketListenerMixin`), so the display stays in lockstep with the server even when its
 * TPS dips. A db-block or callout whose `followsCountdown` names a def's id (= the route id) follows the
 * same state — the block's tint (red while running, green once [Def.finished]), the callout's anchor.
 *
 * Phase starts fire from the dungeon state machine's transitions plus the distinctive opener lines (which
 * re-arm a countdown on wipe restarts, where the re-spoken opener changes no phase).
 * [org.peekaddons.skyblock.client.gui.hud.Hud] watches [version] and rebuilds its widget list lazily —
 * nothing here touches GUI or Fabric classes at load time, so the headless dashboard preview can reload
 * too. (Code-level ability timers with no widget live in [TickTimers], Odin-style.)
 */
object Countdowns {

    /** One compiled countdown. `ticksLeft`/`finished` are the live state; both reset on restart. */
    class Def(
        /** The route id — the widget's HUD position id, its `/pa hud` name tag, and what a
         *  `followsCountdown` refers to. */
        @JvmField val id: String,
        /** The label drawn next to the ticking seconds (the route's display name). */
        @JvmField val label: String,
        @JvmField val totalTicks: Int,
        /** The phase-boundary starts; empty for a countdown started only by its block watches. */
        @JvmField val starts: Set<CountdownStart>,
        /** Blocks that (re)start it when one turns to air (see [watchBlocks] for the arming rules). */
        @JvmField val startBlocks: List<BlockPos>,
        /**
         * The route gating the widget: shown only while the class's dashboard toggle for it is on. Kept
         * as a raw token and resolved against the route roster at check time.
         */
        @JvmField val route: String?,
    ) {
        /** Ticks remaining; negative = inactive (widget hidden, db-block tint at rest). */
        @JvmField var ticksLeft: Int = -1

        /** True once the countdown has run to zero — distinguishes "ended" from "not started yet". */
        @JvmField var finished: Boolean = false

        /** Bumped on every (re)start — a monotonic generation, so once-per-start latches can key off it. */
        @JvmField var startCount: Int = 0

        /** Per-[startBlocks] arming: a watch fires only after its block was SEEN non-air (see [watchBlocks]). */
        @JvmField val blockArmed: BooleanArray = BooleanArray(startBlocks.size)

        /** (Re)starts the countdown from its full duration. */
        fun restart() {
            ticksLeft = totalTicks
            finished = false
            startCount++
        }
    }

    private val routeDefs = ArrayList<Def>()

    @Volatile private var defs: List<Def> = emptyList()
    @Volatile private var defsById: Map<String, Def> = emptyMap()
    @Volatile private var compileVersion = 0

    /** Wall-clock deadline of a `/pa dev countdown` test run, or 0 — see [startTest]. */
    @Volatile private var testDeadlineMs = 0L

    /** The registered countdowns, in route-roster order. */
    @JvmStatic
    fun defs(): List<Def> = defs

    /** The countdown a `followsCountdown` names, or `null`. */
    @JvmStatic
    fun byId(id: String): Def? = defsById[id]

    /** Drops all route-declared countdowns; the roster compile re-adds them. Client thread only. */
    @JvmStatic
    fun clearRouteCountdowns() {
        if (routeDefs.isEmpty()) return
        routeDefs.clear()
        rebuildDefs()
    }

    /**
     * Registers a route-declared countdown (`"countdown": <seconds>` on a route's spot or blockTrigger):
     * a dedicated widget for the route — its id and `/pa hud` tag are the ROUTE id (also what a
     * `followsCountdown` in the same file names), its label the route's display name, and its widget is
     * gated by the route's own toggle. Spots anchor the start to the route's phase(s) opening; block
     * triggers to their watched block turning to air. One countdown per route: a second declaration warns and
     * is ignored. Returns the def, or `null` when skipped.
     */
    @JvmStatic
    fun addRouteCountdown(routeId: String, label: String, seconds: Double,
                          starts: Set<CountdownStart>, blocks: List<BlockPos>): Def? {
        if (defsById.containsKey(routeId)) {
            LOGGER.warn("route '{}': a countdown with that id already exists; ignored", routeId)
            return null
        }
        if (starts.isEmpty() && blocks.isEmpty()) {
            LOGGER.warn("route '{}': countdown has nothing to start it; ignored", routeId)
            return null
        }
        val ticks = (seconds * 20.0).roundToInt()
        if (ticks <= 0) {
            LOGGER.warn("route '{}': countdown of {}s is not positive; ignored", routeId, seconds)
            return null
        }
        val def = Def(routeId, label, ticks, starts, blocks, routeId)
        routeDefs.add(def)
        rebuildDefs()
        return def
    }

    /** Republishes [routeDefs] into [defs]/[defsById] and bumps [version] for the HUD. */
    private fun rebuildDefs() {
        val combined = ArrayList<Def>(routeDefs)
        val index = HashMap<String, Def>(combined.size)
        for (def in combined) index.putIfAbsent(def.id, def)
        defs = combined
        defsById = index
        compileVersion++
    }

    /** Bumped on every roster recompile; lets the HUD rebuild its widget list only when data changed. */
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
        // the dungeon: hide everything. (Within a run, countdowns are short and just run out.) In a run,
        // the tick also samples the block watches.
        ClientTickEvents.END_CLIENT_TICK.register { client ->
            when {
                testing() -> tickDown()
                !SkyblockClient.dungeon().inDungeon() -> for (def in defs) {
                    def.ticksLeft = -1
                    def.finished = false
                    def.blockArmed.fill(false)
                }
                else -> watchBlocks(client)
            }
        }
    }

    /**
     * Samples every def's watched blocks and (re)starts its countdown when one turns to air. A watch arms
     * only when its block is SEEN as non-air, fires on the flip to air, and re-arms on the next non-air
     * sighting — so a pillar that re-forms re-triggers. Unloaded chunks read as air, so a position is
     * sampled only while its chunk is loaded: approaching or leaving the arena can't false-fire.
     */
    private fun watchBlocks(client: Minecraft) {
        if (!SkyblockClient.dungeon().inBoss()) return
        val level = client.level ?: return
        for (def in defs) {
            val blocks = def.startBlocks
            for (i in blocks.indices) {
                val pos = blocks[i]
                if (!level.hasChunkAt(pos)) continue
                if (!level.getBlockState(pos).isAir) {
                    def.blockArmed[i] = true
                } else if (def.blockArmed[i]) {
                    def.blockArmed[i] = false
                    def.restart()
                }
            }
        }
    }

    /** (Re)starts every countdown bound to `start`. */
    private fun onStart(start: CountdownStart) {
        for (def in defs) {
            if (start in def.starts) def.restart()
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
            def.restart()
            maxTicks = maxOf(maxTicks, def.totalTicks)
        }
        testDeadlineMs = System.currentTimeMillis() + maxTicks * 50L + 1000L
        return current.size
    }
}
