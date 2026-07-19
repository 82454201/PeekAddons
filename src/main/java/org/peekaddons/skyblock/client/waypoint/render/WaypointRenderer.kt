package org.peekaddons.skyblock.client.waypoint.render

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.gizmos.GizmoStyle
import net.minecraft.gizmos.Gizmos
import net.minecraft.gizmos.TextGizmo
import net.minecraft.util.ARGB
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.peekaddons.skyblock.client.callout.Callouts
import org.peekaddons.skyblock.client.chat.ChatDispatcher
import org.peekaddons.skyblock.client.config.ClassConfig
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.JSONDataLoader
import org.peekaddons.skyblock.client.data.RouteData
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.dungeon.DungeonState
import org.peekaddons.skyblock.client.gui.hud.widgets.DeathZoneWidget
import org.peekaddons.skyblock.client.gui.hud.widgets.GuideWidget
import org.peekaddons.skyblock.client.waypoint.build.DeathBarriers
import org.peekaddons.skyblock.client.waypoint.build.DungeonBreakerBlockBuilder
import org.peekaddons.skyblock.client.waypoint.build.GoldorSections
import org.peekaddons.skyblock.client.waypoint.build.StormSequence
import org.peekaddons.skyblock.client.waypoint.build.WaypointBuilder
import org.peekaddons.skyblock.client.waypoint.marker.DungeonBreakerBlock
import org.peekaddons.skyblock.client.waypoint.marker.Marker
import org.peekaddons.skyblock.client.waypoint.marker.PathRibbon
import org.peekaddons.skyblock.client.waypoint.marker.Waypoint
import org.peekaddons.skyblock.client.waypoint.render.WaypointIconOverlay.IconMarker
import org.peekaddons.skyblock.client.waypoint.render.WaypointIconOverlay.TextMarker
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Draws the F7 boss-room waypoints in the world.
 *
 * MC 26.x has no Fabric world-render event and renders fully retained-mode, so instead of a `LevelRenderer`
 * mixin we use the vanilla **gizmo** system: gizmos emitted into [Minecraft.collectPerTickGizmos] during a
 * client tick are drawn by `LevelRenderer` every frame until the next tick. So this engine is a tick
 * listener — each tick it asks [WaypointBuilder] for the active set and emits a box, an optional beam, and a
 * distance-labeled billboard for each, all `alwaysOnTop`. For the path-like phases (Maxor, Storm, Necron) it
 * also draws a **tracer chain** linking each phase's spots in order (isolated per phase and per route).
 *
 * When a route's Guide cue fires, the route is **evoked** ([evokedRoutes]): its spots strobe briefly at
 * boosted exposure, and a tracer runs from the crosshair to each of its triggered spots until the player
 * reaches one.
 */
class WaypointRenderer(private val dungeon: DungeonState) {

    /** The phase a callout was last armed for; a change re-arms (clears [firedCallouts]). */
    private var calloutPhase: DungeonPhase? = null

    /** Guide keys of callouts already shown this phase, so each fires once (whatever its anchor). */
    private val firedCallouts = HashSet<String>()

    /**
     * Wall-clock millis each route was evoked — its Guide cue fired this phase. While recent, the route's
     * spots flash at boosted exposure; and until the player reaches one of its triggered spots (which
     * removes the entry, see [evaluateTriggers]), a tracer runs from the crosshair to each of them.
     */
    private val evokedRoutes = HashMap<String, Long>()

    /** The armed block-watch triggers: seen non-air, firing on the flip to air (see [fireBlockTriggers]). */
    private val armedBlockTriggers = HashSet<RouteData.BlockTrigger>()

    /** Block triggers that already fired this phase — one-time: a re-formed block does NOT re-trigger. */
    private val firedBlockTriggers = HashSet<RouteData.BlockTrigger>()

    /** Labels of triggered waypoints that already fired this phase — re-entering the box does not re-cue. */
    private val firedTriggerLabels = HashSet<String>()

    /** Tracks which Goldor section doors are open, gating sectioned waypoints/labels/db-blocks. */
    private val goldorSections = GoldorSections()

    /** The Storm-phase state machine (Tank); reset each time we (re)enter the Storm phase. */
    private val storm = StormSequence()
    private var stormRunning = false

    /** Registers the per-tick emission hook and the Goldor section-progress chat handler. Call once. */
    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(ClientTickEvents.EndTick { client -> onTick(client) })
        // Goldor sections advance off gate-destroyed messages — feed chat in while in that phase. The dungeon
        // state machine subscribes to the dispatcher first, so for the line that *enters* BOSS_GOLDOR the
        // phase is already updated by the time this handler sees it.
        ChatDispatcher.subscribe { _, lower ->
            if (dungeon.phase() == DungeonPhase.BOSS_GOLDOR) goldorSections.onChat(lower)
        }
    }

    private fun onTick(client: Minecraft) {
        // Reset the icon overlay each tick; the active branches below republish it when they have icons.
        WaypointIconOverlay.clear()
        val player = client.player ?: return
        if (!PeekConfig.get().modEnabled || client.level == null) return
        // The death barriers are live during the real Goldor fight, and also in the dev preview or while
        // the boxes are drawn (`/pa dev deathbarrier`), so they can be verified in place outside a run. The
        // door watches tick first — an opened section door retires its barrier — then the still-lethal
        // boxes draw and the "Death zone alert" (text widget + red vignette, a class-independent safety
        // cue) is pushed.
        val barriersLive = devPreview || DeathBarriers.shown() ||
            (dungeon.inSeventhFloorBoss() && dungeon.phase() == DungeonPhase.BOSS_GOLDOR)
        if (barriersLive) DeathBarriers.tick(client.level!!)
        if (DeathBarriers.shown()) emitDeathBarriers(client)
        DeathZoneWidget.setInZone(barriersLive && DeathBarriers.intersects(player.boundingBox))
        // Dev preview short-circuits the dungeon gating: draw every waypoint anywhere (singleplayer testing).
        if (devPreview) {
            emitPreview(client)
            return
        }
        // Only the floor this mod targets, and only inside the boss fight.
        if (!dungeon.inSeventhFloorBoss()) {
            calloutPhase = null // left the fight — re-arm callouts on re-entry
            firedCallouts.clear()
            evokedRoutes.clear()
            armedBlockTriggers.clear()
            firedBlockTriggers.clear()
            firedTriggerLabels.clear()
            goldorSections.reset()
            // Not while barrier verification is running (`/pa dev deathbarrier`; the dev preview returned
            // above): a per-tick reset would wipe the door watches' seen-standing state between ticks.
            if (!DeathBarriers.shown()) DeathBarriers.reset()
            stormRunning = false
            return
        }

        val localClass = dungeon.localClass()
        val classConfig = PeekConfig.get().forClass(localClass)
        if (!classConfig.enabled) return

        val phase = dungeon.phase()
        val millisInPhase = dungeon.millisInPhase()

        // Guidance (the "Guide" HUD widget) fires regardless of the per-boss visibility toggle.
        fireCallouts(phase, localClass, millisInPhase)
        fireBlockTriggers(client, phase, localClass, classConfig)

        // Storm (Tank) is a guided state machine — delegate to StormSequence (it also pushes Storm titles).
        val waypoints: List<Waypoint>
        if (phase == DungeonPhase.BOSS_STORM && localClass == DungeonClass.TANK) {
            if (!stormRunning) {
                storm.reset()
                stormRunning = true
            }
            // The guided sequence, joined by the phase's built waypoints so Storm routes (their spots,
            // evocation flash and tracer) reach a Tank too. Chains never cross routes, so the sets stay
            // visually separate.
            waypoints = storm.update(client, millisInPhase, ARGB.opaque(classConfig.color.argb())) +
                WaypointBuilder.forPhase(phase, localClass, classConfig, millisInPhase, goldorSections)
        } else {
            stormRunning = false
            waypoints = WaypointBuilder.forPhase(phase, localClass, classConfig, millisInPhase, goldorSections)
        }

        // Per-boss visibility toggle (dashboard): hides this boss's in-world waypoints only.
        val localVisible = classConfig.phaseVisible(phase) && waypoints.isNotEmpty()

        // Standalone chevron routes for this class/phase (peers of the spots), hidden with the per-boss toggle.
        val paths = if (classConfig.phaseVisible(phase)) {
            WaypointBuilder.pathsFor(phase, localClass, classConfig, goldorSections)
        } else {
            emptyList()
        }

        // Containment triggers fire only while their spot is part of the local player's shown route.
        evaluateTriggers(client, if (localVisible) waypoints else emptyList())

        // Dungeon Breaker blocks (and their text labels) highlight independently of the visibility gate.
        val dbBlocks = DungeonBreakerBlockBuilder.forPhase(phase, localClass, goldorSections)
        val dbLabels = DungeonBreakerBlockBuilder.labelsForPhase(phase, localClass, goldorSections)

        if (!localVisible && dbBlocks.isEmpty() && dbLabels.isEmpty() && paths.isEmpty()) return

        val eye = player.eyePosition
        // Route our gizmos into the per-tick collector; drained and drawn by LevelRenderer each frame.
        client.collectPerTickGizmos().use {
            if (localVisible) {
                emitGroup(waypoints, eye, phaseHasTracerChain(phase))
                emitCrosshairTracers(player, waypoints)
            }
            emitPaths(paths, eye)
            emitMarkers(dbBlocks, eye)
        }
        // Sprites and text can't be drawn as gizmos — hand them to the HUD overlay to project + draw.
        val icons = ArrayList<IconMarker>()
        if (localVisible) collectIcons(waypoints, icons)
        collectIcons(dbBlocks, icons)
        WaypointIconOverlay.publish(icons, dbLabelMarkers(dbLabels))
    }

    /** Text markers for each db-block label, in the configured db-block color, for the HUD overlay. */
    private fun dbLabelMarkers(labels: List<RouteData.TextLabel>): List<TextMarker> {
        if (labels.isEmpty() || !PeekConfig.get().dbBlocksEnabled) return emptyList()
        val color = vibrant(ARGB.opaque(PeekConfig.get().dbBlockColor.argb()))
        return labels.map { TextMarker(it.center, it.text, color, DB_LABEL_SCALE) }
    }

    /** Adds an icon marker (at its center, in its own tint) for each icon-bearing marker in the list. */
    private fun collectIcons(markers: List<Marker>, out: MutableList<IconMarker>) {
        val config = PeekConfig.get()
        for (marker in markers) {
            // Icons follow their marker family's master toggle, like the boxes they decorate.
            if (!(if (marker is DungeonBreakerBlock) config.dbBlocksEnabled else config.spotsEnabled)) continue
            val icon = marker.icon ?: continue
            out.add(IconMarker(marker.center, icon.texture, icon.size, marker.iconArgb))
        }
    }

    /**
     * Sends the party-chat callout for a `partychat.json` key — the dashboard override stored under the
     * key, else the template — honoring the per-key enable toggle; no-op for `null`. The `/pa dev`
     * preview has no party to talk to, so it echoes the would-be `/pc` locally instead of sending.
     */
    private fun fireCallout(key: String?) {
        if (key == null) return
        val callouts = PeekConfig.get().callouts
        if (!callouts.isEnabled(key)) return
        val text = callouts.textOr(key, JSONDataLoader.partyChatText(key)) ?: return
        if (devPreview) Callouts.echoLocally(text) else Callouts.send(text)
    }

    /**
     * Shows each triggered waypoint's message the first time the player enters its box — once per phase,
     * like every Guide cue: leaving and re-entering does not re-fire (the latch clears with the phase, or
     * on leaving the fight). Waypoints without a trigger are ignored.
     */
    private fun evaluateTriggers(client: Minecraft, triggerable: List<Waypoint>) {
        val playerBox = client.player!!.boundingBox
        for (waypoint in triggerable) {
            val trigger = waypoint.trigger ?: continue
            if (!waypoint.box.intersects(playerBox)) continue
            // Reaching a triggered spot ends its route's evocation (flash + crosshair tracer) — even when
            // the trigger itself fired on an earlier entry.
            waypoint.route?.let { evokedRoutes.remove(it) }
            val label = waypoint.label ?: continue
            // add() latches the label for the phase (and dedupes one shared by two entries).
            if (firedTriggerLabels.add(label)) {
                GuideWidget.show(trigger.message) // first entry this phase
                fireCallout(trigger.calloutKey)
            }
        }
    }

    /**
     * Dev preview: draw the static route waypoints (plus Storm spots for Tank), ignoring dungeon state but
     * honoring each class's per-boss visibility toggles. Each (class, phase) group is emitted on its own so
     * the tracer chain links only same-phase spots.
     */
    private fun emitPreview(client: Minecraft) {
        val config = PeekConfig.get()
        val filter = devPreviewClass
        val eye = client.player!!.eyePosition
        val icons = ArrayList<IconMarker>()
        val triggerable = ArrayList<Waypoint>()
        // Dungeon Breaker blocks (and labels), across all phases; restricted to one class when previewing one.
        val dbBlocks = DungeonBreakerBlockBuilder.allForPreview(filter)
        val dbLabels = DungeonBreakerBlockBuilder.allLabelsForPreview(filter)
        client.collectPerTickGizmos().use {
            for (group in WaypointBuilder.allForPreview(config, filter)) {
                emitGroup(group.waypoints, eye, phaseHasTracerChain(group.phase))
                collectIcons(group.waypoints, icons)
                triggerable.addAll(group.waypoints)
            }
            // Storm is Tank-only; include it only when previewing all classes or Tank, if the toggle is on.
            if (filter == null || filter == DungeonClass.TANK) {
                val tank = config.forClass(DungeonClass.TANK)
                if (tank.phaseVisible(DungeonPhase.BOSS_STORM)) {
                    emitGroup(StormSequence.previewWaypoints(ARGB.opaque(tank.color.argb())), eye, true)
                }
            }
            emitPaths(WaypointBuilder.pathsForPreview(config, filter), eye)
            emitMarkers(dbBlocks, eye)
        }
        collectIcons(dbBlocks, icons)
        WaypointIconOverlay.publish(icons, dbLabelMarkers(dbLabels))
        // Let triggers fire in the preview too, so /pa dev can test them in singleplayer.
        evaluateTriggers(client, triggerable)
    }

    /**
     * Fires each visible block-watch trigger when its block turns to air: the Guide message shows and any
     * party-chat callout sends, exactly like walking into a triggered spot. A watch arms only when its
     * block is SEEN as non-air (loaded chunk) and fires on the flip to air — **once per phase entry**: a
     * block that re-forms and turns to air again does not re-trigger (the latch clears with the phase, or on
     * leaving the fight). The section + route-toggle gates are checked at fire time, like any element.
     */
    private fun fireBlockTriggers(client: Minecraft, phase: DungeonPhase, localClass: DungeonClass,
                                  classConfig: ClassConfig) {
        val triggers = WaypointBuilder.blockTriggersFor(phase, localClass)
        if (triggers.isEmpty()) return
        val level = client.level ?: return
        for (blockTrigger in triggers) {
            if (blockTrigger in firedBlockTriggers) continue // one-time: spent for this phase
            if (!WaypointBuilder.elementVisible(blockTrigger, classConfig, goldorSections, phase)) continue
            if (!level.hasChunkAt(blockTrigger.pos)) continue
            if (!level.getBlockState(blockTrigger.pos).isAir) {
                armedBlockTriggers.add(blockTrigger)
            } else if (armedBlockTriggers.remove(blockTrigger)) {
                firedBlockTriggers.add(blockTrigger)
                GuideWidget.show(blockTrigger.trigger.message)
                fireCallout(blockTrigger.trigger.calloutKey)
            }
        }
    }

    /** Shows each phase callout once, on the "Guide" HUD widget, when its time arrives. */
    private fun fireCallouts(phase: DungeonPhase, localClass: DungeonClass, millisInPhase: Long) {
        if (phase != calloutPhase) {
            calloutPhase = phase
            firedCallouts.clear()
            evokedRoutes.clear() // the evoked spots left with their phase
            armedBlockTriggers.clear() // ...and so did the watched blocks
            firedBlockTriggers.clear()
            firedTriggerLabels.clear()
        }
        val elapsedSec = (millisInPhase / 1000L).toInt()
        val classConfig = PeekConfig.get().forClass(localClass)
        for (callout in WaypointBuilder.calloutsFor(phase, localClass)) {
            // A route-carried callout obeys the route's dashboard toggle, checked before the once-per-key
            // latch so a route toggled on mid-phase still gets its cue.
            val route = callout.route
            if (route != null && !classConfig.routeEnabled(route)) continue
            if (!calloutDue(callout, elapsedSec)) continue
            GuideWidget.show(callout.message)
            // A route's cue also evokes it in-world: its spots flash and its crosshair tracer spawns.
            if (route != null) evokedRoutes[route] = System.currentTimeMillis()
        }
    }

    /**
     * Whether the callout's moment has arrived and it hasn't fired yet. Every callout fires ONCE per phase
     * (the shared [firedCallouts] latch, cleared on phase change or on leaving the fight, so a wipe
     * re-arms). The anchor only decides WHEN the moment is: a phase-anchored callout is due at
     * [TimedCallout.atSec] into the phase; a countdown-anchored one (`followsCountdown`) atSec after its
     * countdown's latest (re)start; a timer-anchored one (`afterTimer`) atSec after its tick timer RUNS
     * OUT — i.e. after the ability lands. A restarted countdown/timer does NOT re-cue a spent callout.
     */
    private fun calloutDue(callout: RouteData.TimedCallout, phaseElapsedSec: Int): Boolean {
        val timer = callout.timer
        if (timer != null) {
            if (timer.startCount == 0 || timer.elapsedTicks < 0) return false // never armed / fight reset
            if (timer.elapsedTicks < timer.totalTicks + callout.atSec * 20) return false
            return firedCallouts.add(callout.key)
        }
        val countdown = callout.countdown
            ?: return phaseElapsedSec >= callout.atSec && firedCallouts.add(callout.key)
        if (countdown.startCount == 0) return false // never started
        val elapsedTicks = when {
            countdown.ticksLeft >= 0 -> countdown.totalTicks - countdown.ticksLeft
            countdown.finished -> Int.MAX_VALUE // ran out — any atSec beyond its length is due
            else -> return false // reset since its last run
        }
        if (elapsedTicks < callout.atSec * 20) return false
        return firedCallouts.add(callout.key)
    }

    /** Draws each marker in the list (box + its decorations); no tracer chain. */
    private fun emitMarkers(markers: List<Marker>, eye: Vec3) {
        for (marker in markers) emitMarker(marker, eye)
    }

    /**
     * Draws the still-lethal [DeathBarriers] boxes in warning red (`/pa dev deathbarrier`) — a barrier whose
     * section door has opened is not drawn. Its own gizmo window: it runs before the dungeon gating, so
     * it must not depend on the main emission block executing.
     */
    private fun emitDeathBarriers(client: Minecraft) {
        val fill = ARGB.multiplyAlpha(DEATH_BARRIER_COLOR, DEATH_BARRIER_FILL_ALPHA)
        client.collectPerTickGizmos().use {
            for (barrier in DeathBarriers.lethalBoxes()) {
                Gizmos.cuboid(barrier, GizmoStyle.strokeAndFill(DEATH_BARRIER_COLOR, STROKE_WIDTH, fill))
                    .setAlwaysOnTop()
            }
        }
    }

    /** Draws every waypoint's marker, then (when `chain`) the tracer linking this phase's spots. */
    private fun emitGroup(waypoints: List<Waypoint>, eye: Vec3, chain: Boolean) {
        if (!PeekConfig.get().spotsEnabled) return // the Spots master toggle hides the chain too
        emitMarkers(waypoints, eye)
        if (chain) emitChain(waypoints)
    }

    /**
     * A tracer chain: a line from each waypoint to the next, using the configured thickness + opacity.
     * Chains stay inside one route — a line is never drawn between waypoints of different routes (or
     * between a route's waypoints and the class's own untagged ones).
     */
    private fun emitChain(waypoints: List<Waypoint>) {
        if (waypoints.size < 2) return
        val config = PeekConfig.get()
        if (!config.tracersEnabled) return
        val width = config.tracerThickness
        val alpha = config.tracerAlpha
        for (i in 0 until waypoints.size - 1) {
            val from = waypoints[i]
            val to = waypoints[i + 1]
            if (!from.tracer || !to.tracer) continue // tracer:false neither gives nor receives a chain line
            if (from.route != to.route) continue // chains never cross routes
            val color = ARGB.multiplyAlpha(ARGB.opaque(vibrant(from.color)), alpha)
            Gizmos.line(from.connectPoint, to.connectPoint, color, width).setAlwaysOnTop()
        }
    }

    /**
     * Whether the marker is on a bright pulse of its evocation flash: for [FLASH_DURATION_MS] after its
     * route's cue fires, the route's spots strobe every [FLASH_HALF_PERIOD_MS] between the class color and
     * [FLASH_BOOST]× exposure.
     */
    private fun flashPulse(marker: Marker): Boolean {
        if (evokedRoutes.isEmpty() || marker !is Waypoint) return false
        val evokedAt = evokedRoutes[marker.route ?: return false] ?: return false
        val since = System.currentTimeMillis() - evokedAt
        return since < FLASH_DURATION_MS && (since / FLASH_HALF_PERIOD_MS) % 2L == 0L
    }

    /**
     * The in-world rendering form of a configured color: a dark color is made vivid — uniformly scaled
     * (hue kept) until its brightest channel is full, then pulled toward white until its perceived
     * luminance reaches [VIBRANT_LUMINANCE] — while an already-luminous color passes through unchanged.
     * Applied at every point the renderer consumes a color, so boxes, pads, beams, labels, chains and
     * tracers all pop against the dark boss rooms; dashboard swatches keep the true configured color.
     */
    private fun vibrant(color: Int): Int {
        var r = ARGB.red(color)
        var g = ARGB.green(color)
        var b = ARGB.blue(color)
        val max = maxOf(r, g, b)
        if (max == 0) return color // pure black carries no hue to brighten
        if (max < 255) {
            val scale = 255.0f / max
            r = (r * scale).toInt()
            g = (g * scale).toInt()
            b = (b * scale).toInt()
        }
        val luminance = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255.0f
        if (luminance < VIBRANT_LUMINANCE) {
            // Blending toward white moves luminance linearly to 1; this t lands exactly on the floor.
            val t = (VIBRANT_LUMINANCE - luminance) / (1.0f - luminance)
            r += ((255 - r) * t).toInt()
            g += ((255 - g) * t).toInt()
            b += ((255 - b) * t).toInt()
        }
        return ARGB.color(ARGB.alpha(color), r, g, b)
    }

    /**
     * The color at flash exposure: uniformly brightened to full value (up to [FLASH_BOOST]×, hue kept —
     * no per-channel clipping), then pulled [FLASH_WHITEN] of the way to white. The uniform scale is what
     * makes dark class colors flash as vibrantly as bright ones, instead of tripling to a still-dark shade.
     */
    private fun boostColor(color: Int): Int {
        val r = ARGB.red(color)
        val g = ARGB.green(color)
        val b = ARGB.blue(color)
        val max = maxOf(r, g, b)
        val scale = if (max == 0) 1.0f else minOf(FLASH_BOOST, 255.0f / max)
        return ARGB.color(
            ARGB.alpha(color),
            whiten((r * scale).toInt()),
            whiten((g * scale).toInt()),
            whiten((b * scale).toInt()),
        )
    }

    /** One channel pulled [FLASH_WHITEN] of the way to 255. */
    private fun whiten(channel: Int): Int = channel + ((255 - channel) * FLASH_WHITEN).toInt()

    /**
     * The evocation tracer: a line from the crosshair to each evoked route's triggered spots, spawned when
     * the route's cue fires and kept until the player reaches one ([evaluateTriggers] un-evokes the route
     * there) or the phase ends. Spots with `tracer: false` opt out, as they do for chains.
     */
    private fun emitCrosshairTracers(player: Player, waypoints: List<Waypoint>) {
        val config = PeekConfig.get()
        if (evokedRoutes.isEmpty() || !config.spotsEnabled || !config.tracersEnabled) return
        // Start a little ahead of the eye along the view, so the line reads as leaving the crosshair.
        val start = player.eyePosition.add(player.lookAngle.scale(CROSSHAIR_TRACER_LEAD))
        for (waypoint in waypoints) {
            val route = waypoint.route ?: continue
            if (waypoint.trigger == null || !waypoint.tracer || route !in evokedRoutes) continue
            val color = ARGB.multiplyAlpha(ARGB.opaque(vibrant(waypoint.color)), config.tracerAlpha)
            Gizmos.line(start, waypoint.connectPoint, color, config.tracerThickness).setAlwaysOnTop()
        }
    }

    /**
     * Draws one [Marker]: its box (stroke + translucent fill) always, then whichever decorations it carries —
     * a beam and a floating label with live distance. A plain db-block opts into none of the extras. On a
     * bright pulse of its route's evocation flash, the whole marker draws at boosted exposure.
     */
    private fun emitMarker(marker: Marker, eye: Vec3) {
        // Master toggle, glow (fill opacity) and outline thickness come from the Settings sliders, per
        // marker family (Dungeon Breaker Blocks vs Spots).
        val config = PeekConfig.get()
        val isDbBlock = marker is DungeonBreakerBlock
        if (!(if (isDbBlock) config.dbBlocksEnabled else config.spotsEnabled)) return
        val flash = flashPulse(marker)
        val base = vibrant(marker.color)
        val color = if (flash) boostColor(base) else base
        val glow = if (isDbBlock) config.dbBlockGlow else config.spotGlow
        val baseWidth = if (isDbBlock) config.dbBlockThickness else config.spotThickness
        val fillAlpha = if (flash) minOf(1.0f, glow * FLASH_BOOST) else glow
        val distance = eye.distanceTo(marker.center)
        val strokeWidth = strokeWidthAt(distance, baseWidth) * (if (flash) FLASH_BOOST else 1.0f)
        val stroke = ARGB.opaque(color)
        val fill = ARGB.multiplyAlpha(color, fillAlpha)

        // A one-block-tall waypoint spot reads better as a floor pad than a full cube. Taller spots and all
        // db-blocks keep the regular stroked-and-filled cuboid.
        if (marker is Waypoint && abs(marker.box.ysize - 1.0) < 1.0e-3) {
            emitFadeBox(marker.box, color, fillAlpha, strokeWidth)
        } else {
            Gizmos.cuboid(marker.box, GizmoStyle.strokeAndFill(stroke, strokeWidth, fill)).setAlwaysOnTop()
        }

        if (marker.beam) {
            val box = marker.box
            val beam = AABB(
                box.minX + 0.35, box.minY, box.minZ + 0.35,
                box.maxX - 0.35, box.minY + BEAM_HEIGHT, box.maxZ - 0.35,
            )
            Gizmos.cuboid(beam, GizmoStyle.fill(ARGB.multiplyAlpha(color, BEAM_ALPHA))).setAlwaysOnTop()
        }

        val label = marker.label
        if (label != null) {
            val text = "$label  ${distance.roundToInt()}m"
            val labelPos = marker.center.add(0.0, marker.box.ysize / 2.0 + 0.6, 0.0)
            Gizmos.billboardText(text, labelPos, TextGizmo.Style.forColorAndCentered(stroke)).setAlwaysOnTop()
        }
    }

    /**
     * The outline width for a marker [distance] blocks away: `base` up close, growing linearly
     * from [OUTLINE_GROW_START] to [OUTLINE_GROW_MAX]× at [OUTLINE_GROW_END] blocks and capped there. The
     * gizmo stroke is screen-space, so without this a far (tiny) box keeps only a hairline outline; the
     * growth undoes that, and melts back to the plain width as the player approaches.
     */
    private fun strokeWidthAt(distance: Double, base: Float): Float {
        if (distance <= OUTLINE_GROW_START) return base
        val t = ((distance - OUTLINE_GROW_START) / (OUTLINE_GROW_END - OUTLINE_GROW_START))
            .coerceAtMost(1.0).toFloat()
        return base * (1.0f + (OUTLINE_GROW_MAX - 1.0f) * t)
    }

    /**
     * Draws a one-block-tall spot as a fading pad: an outlined base square on the floor, the fill fading from
     * [fillAlpha] at the base up to nothing at the top. The gizmo fill is a single flat color, so the fade is
     * faked by stacking thin fill-only slices whose alpha ramps down with height.
     */
    private fun emitFadeBox(box: AABB, color: Int, fillAlpha: Float, strokeWidth: Float) {
        val h = box.ysize
        for (i in 0 until FADE_SLICES) {
            val sliceMinY = box.minY + h * i / FADE_SLICES
            val sliceMaxY = box.minY + h * (i + 1) / FADE_SLICES
            val t = (i + 0.5f) / FADE_SLICES // 0 at the base, 1 at the top
            val sliceFill = ARGB.multiplyAlpha(color, fillAlpha * (1.0f - t))
            val slice = AABB(box.minX, sliceMinY, box.minZ, box.maxX, sliceMaxY, box.maxZ)
            Gizmos.cuboid(slice, GizmoStyle.fill(sliceFill)).setAlwaysOnTop()
        }
        // Base outline: a flat square ring on the floor of the spot (a degenerate, zero-height cuboid).
        val base = AABB(box.minX, box.minY, box.minZ, box.maxX, box.minY, box.maxZ)
        Gizmos.cuboid(base, GizmoStyle.stroke(ARGB.opaque(color), strokeWidth)).setAlwaysOnTop()
    }

    /** Draws each standalone [PathRibbon] as its flowing chevron trail (Settings → Path master toggle). */
    private fun emitPaths(paths: List<PathRibbon>, eye: Vec3) {
        if (!PeekConfig.get().pathsEnabled) return
        for (path in paths) emitPath(path.points, path.color, eye)
    }

    /**
     * Draws a polyline as a dense ribbon of chevrons (">>>>") pointing along the route toward its end,
     * scrolling forward over time so it reads as a flowing arrow trail. Chevrons are placed at fixed
     * arc-length intervals across the whole polyline. Re-emitted each tick, so the phase comes from wall-clock.
     */
    private fun emitPath(path: List<Vec3>, color: Int, eye: Vec3) {
        var total = 0.0
        for (i in 0 until path.size - 1) total += path[i + 1].distanceTo(path[i])
        if (total < 1.0e-3) return
        val config = PeekConfig.get()
        val size = config.arrowSize.toDouble()
        val spacing = size * config.arrowSpacing
        if (spacing < 1.0e-2) return
        val chevronColor = ARGB.multiplyAlpha(ARGB.opaque(vibrant(color)), config.arrowAlpha)
        val thickness = config.arrowThickness

        // Walk the polyline placing a chevron every `spacing` of arc length, scrolled forward at the configured
        // blocks/second. Cast the time to double first — a `long * float` would quantize and freeze it.
        var nextDist = System.currentTimeMillis().toDouble() * config.arrowSpeed / 1000.0 % spacing
        var segStart = 0.0
        for (i in 0 until path.size - 1) {
            val a = path[i]
            val b = path[i + 1]
            val segLen = b.distanceTo(a)
            if (segLen < 1.0e-3) continue
            val dir = b.subtract(a).scale(1.0 / segLen)
            var perp = dir.cross(Vec3(0.0, 1.0, 0.0))
            perp = if (perp.lengthSqr() < 1.0e-6) Vec3(1.0, 0.0, 0.0) else perp.normalize()
            while (nextDist < segStart + segLen) {
                val pos = a.add(dir.scale(nextDist - segStart))
                // Thin the (screen-space) line with distance so it keeps proportion to the shrinking chevron.
                val dist = maxOf(eye.distanceTo(pos), ARROW_THICKNESS_REF_DIST)
                val scaledThickness = (thickness * ARROW_THICKNESS_REF_DIST / dist).toFloat()
                emitChevron(pos, dir, perp, chevronColor, size, scaledThickness)
                nextDist += spacing
            }
            segStart += segLen
        }
    }

    /** A single ">"-shaped chevron at `pos`, pointing along `dir` (`perp` horizontal). */
    private fun emitChevron(pos: Vec3, dir: Vec3, perp: Vec3, color: Int, size: Double, thickness: Float) {
        val tip = pos.add(dir.scale(size))
        val back = pos.subtract(dir.scale(size))
        val left = back.add(perp.scale(size))
        val right = back.subtract(perp.scale(size))
        Gizmos.line(left, tip, color, thickness).setAlwaysOnTop()
        Gizmos.line(right, tip, color, thickness).setAlwaysOnTop()
    }

    companion object {
        private const val STROKE_WIDTH = 2.0f

        /** Warning red of the `/pa dev deathbarrier` boxes, matching the Death zone alert widget. */
        private val DEATH_BARRIER_COLOR = 0xFFFF3B3B.toInt()

        /** Kept faint — the barriers are room-sized, a regular fill would wash out the whole view. */
        private const val DEATH_BARRIER_FILL_ALPHA = 0.12f
        private const val BEAM_ALPHA = 0.10f
        private const val BEAM_HEIGHT = 24.0
        private const val DB_LABEL_SCALE = 1.5f
        private const val FADE_SLICES = 12
        private const val ARROW_THICKNESS_REF_DIST = 5.0

        /** Evocation flash: how long a just-evoked route's spots strobe. */
        private const val FLASH_DURATION_MS = 2000L

        /** Half a strobe cycle — bright↔normal every 100ms, i.e. 5 full flashes per second. */
        private const val FLASH_HALF_PERIOD_MS = 100L

        /** "+200%" multiplier of a bright pulse: brightness cap, fill alpha, and outline thickness. */
        private const val FLASH_BOOST = 3.0f

        /** How far a bright pulse pulls each channel toward white, on top of the brightness scale. */
        private const val FLASH_WHITEN = 0.4f

        /** Perceived-luminance floor every rendered color is lifted to (BT.709 weights), for dark rooms. */
        private const val VIBRANT_LUMINANCE = 0.6f

        /** Distance (blocks) where marker outlines start growing; nearer markers keep their base width. */
        private const val OUTLINE_GROW_START = 12.0

        /** Distance where the outline growth stops — [OUTLINE_GROW_MAX]× from here on out. */
        private const val OUTLINE_GROW_END = 60.0

        /** Far-outline multiplier reached at [OUTLINE_GROW_END]. */
        private const val OUTLINE_GROW_MAX = 3.0f

        /** How far ahead of the eye the evocation tracer starts, so it reads as leaving the crosshair. */
        private const val CROSSHAIR_TRACER_LEAD = 0.75

        /**
         * Dev-only preview toggle (see `/pa dev`): when on, waypoints are drawn at once ignoring dungeon/floor
         * state. [devPreviewClass] narrows it to one class; `null` means every class. Static so the chat
         * command can flip them without a handle to the renderer.
         */
        private var devPreview = false
        private var devPreviewClass: DungeonClass? = null

        /** Toggles the all-class dev preview, clearing any class filter. Returns the new on/off state. */
        @JvmStatic
        fun toggleDevPreview(): Boolean {
            if (devPreview && devPreviewClass == null) {
                devPreview = false
            } else {
                devPreview = true
                devPreviewClass = null
            }
            return devPreview
        }

        /**
         * Shows the dev preview filtered to a single class, or toggles it off if that same class's preview is
         * already showing. Returns the new on/off state.
         */
        @JvmStatic
        fun toggleDevPreview(dungeonClass: DungeonClass): Boolean {
            if (devPreview && devPreviewClass == dungeonClass) {
                devPreview = false
                devPreviewClass = null
                return false
            }
            devPreview = true
            devPreviewClass = dungeonClass
            return true
        }

        /** Whether the given phase's waypoints form an ordered path linked by a tracer chain. */
        private fun phaseHasTracerChain(phase: DungeonPhase): Boolean =
            phase == DungeonPhase.BOSS_MAXOR || phase == DungeonPhase.BOSS_STORM || phase == DungeonPhase.BOSS_NECRON
    }
}
