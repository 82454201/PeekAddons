package org.peekaddons.skyblock.client.waypoint.render

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.gizmos.GizmoStyle
import net.minecraft.gizmos.Gizmos
import net.minecraft.gizmos.TextGizmo
import net.minecraft.util.ARGB
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.peekaddons.skyblock.client.callout.Callouts
import org.peekaddons.skyblock.client.chat.ChatDispatcher
import org.peekaddons.skyblock.client.config.PeekConfig
import org.peekaddons.skyblock.client.data.RouteData
import org.peekaddons.skyblock.client.dungeon.DungeonClass
import org.peekaddons.skyblock.client.dungeon.DungeonPhase
import org.peekaddons.skyblock.client.dungeon.DungeonState
import org.peekaddons.skyblock.client.gui.hud.widgets.GuideWidget
import org.peekaddons.skyblock.client.waypoint.build.DungeonBreakerBlockBuilder
import org.peekaddons.skyblock.client.waypoint.build.GoldorSections
import org.peekaddons.skyblock.client.waypoint.build.StormSequence
import org.peekaddons.skyblock.client.waypoint.build.WaypointBuilder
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
 */
class WaypointRenderer(private val dungeon: DungeonState) {

    /** The phase a callout was last armed for; a change re-arms (clears [firedCallouts]). */
    private var calloutPhase: DungeonPhase? = null

    /** Guide keys of callouts already shown this phase, so each fires once. */
    private val firedCallouts = HashSet<String>()

    /** Labels of triggered waypoints the player is currently within range of, so each fires once per entry. */
    private var insideTriggerLabels = HashSet<String>()

    /** Scratch set swapped with [insideTriggerLabels] each evaluation, so no per-tick allocation. */
    private var insideScratch = HashSet<String>()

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
        // Dev preview short-circuits the dungeon gating: draw every waypoint anywhere (singleplayer testing).
        if (devPreview) {
            emitPreview(client)
            return
        }
        // Only the floor this mod targets, and only inside the boss fight.
        if (!dungeon.inSeventhFloorBoss()) {
            calloutPhase = null // left the fight — re-arm callouts on re-entry
            firedCallouts.clear()
            insideTriggerLabels.clear()
            goldorSections.reset()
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

        // Storm (Tank) is a guided state machine — delegate to StormSequence (it also pushes Storm titles).
        val waypoints: List<Waypoint>
        if (phase == DungeonPhase.BOSS_STORM && localClass == DungeonClass.TANK) {
            if (!stormRunning) {
                storm.reset()
                stormRunning = true
            }
            waypoints = storm.update(client, millisInPhase, ARGB.opaque(classConfig.color.argb()))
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
            if (localVisible) emitGroup(waypoints, eye, phaseHasTracerChain(phase))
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
        if (labels.isEmpty()) return emptyList()
        val color = ARGB.opaque(PeekConfig.get().dbBlockColor.argb())
        return labels.map { TextMarker(it.center, it.text, color, DB_LABEL_SCALE) }
    }

    /** Adds an icon marker (at its center, in its own tint) for each icon-bearing marker in the list. */
    private fun collectIcons(markers: List<Marker>, out: MutableList<IconMarker>) {
        for (marker in markers) {
            val icon = marker.icon ?: continue
            out.add(IconMarker(marker.center, icon.texture, icon.size, marker.iconArgb))
        }
    }

    /**
     * Shows each triggered waypoint's message once when the player enters its box, re-arming on exit (or when
     * the waypoint goes away). Waypoints without a trigger are ignored.
     */
    private fun evaluateTriggers(client: Minecraft, triggerable: List<Waypoint>) {
        val playerBox = client.player!!.boundingBox
        val stillInside = insideScratch
        stillInside.clear()
        for (waypoint in triggerable) {
            val trigger = waypoint.trigger ?: continue
            if (!waypoint.box.intersects(playerBox)) continue
            val label = waypoint.label ?: continue
            // add() dedupes a label shared by two entries so it fires once.
            if (stillInside.add(label) && !insideTriggerLabels.contains(label)) {
                GuideWidget.show(trigger.message) // newly entered the box
                // Auto party-chat callout, if the spot carries one and it's enabled. The /pa dev preview
                // has no party to talk to, so it echoes the would-be /pc locally instead of sending.
                val callout = trigger.callout
                val callouts = PeekConfig.get().callouts
                if (callout != null && callouts.isEnabled(label)) {
                    val text = callouts.textOr(label, callout)!!
                    if (devPreview) Callouts.echoLocally(text) else Callouts.send(text)
                }
            }
        }
        insideScratch = insideTriggerLabels
        insideTriggerLabels = stillInside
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

    /** Shows each phase callout once, on the "Guide" HUD widget, when its time arrives. */
    private fun fireCallouts(phase: DungeonPhase, localClass: DungeonClass, millisInPhase: Long) {
        if (phase != calloutPhase) {
            calloutPhase = phase
            firedCallouts.clear()
        }
        val elapsedSec = (millisInPhase / 1000L).toInt()
        for (callout in WaypointBuilder.calloutsFor(phase, localClass)) {
            if (elapsedSec >= callout.atSec && firedCallouts.add(callout.key)) {
                GuideWidget.show(callout.message)
            }
        }
    }

    /** Draws each marker in the list (box + its decorations); no tracer chain. */
    private fun emitMarkers(markers: List<Marker>, eye: Vec3) {
        for (marker in markers) emitMarker(marker, eye)
    }

    /** Draws every waypoint's marker, then (when `chain`) the tracer linking this phase's spots. */
    private fun emitGroup(waypoints: List<Waypoint>, eye: Vec3, chain: Boolean) {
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
        val width = config.tracerThickness
        val alpha = config.tracerAlpha
        for (i in 0 until waypoints.size - 1) {
            val from = waypoints[i]
            val to = waypoints[i + 1]
            if (!from.tracer || !to.tracer) continue // tracer:false neither gives nor receives a chain line
            if (from.route != to.route) continue // chains never cross routes
            val color = ARGB.multiplyAlpha(ARGB.opaque(from.color), alpha)
            Gizmos.line(from.connectPoint, to.connectPoint, color, width).setAlwaysOnTop()
        }
    }

    /**
     * Draws one [Marker]: its box (stroke + translucent fill) always, then whichever decorations it carries —
     * a beam and a floating label with live distance. A plain db-block opts into none of the extras.
     */
    private fun emitMarker(marker: Marker, eye: Vec3) {
        val color = marker.color
        val stroke = ARGB.opaque(color)
        val fill = ARGB.multiplyAlpha(color, FILL_ALPHA)

        // A one-block-tall waypoint spot reads better as a floor pad than a full cube. Taller spots and all
        // db-blocks keep the regular stroked-and-filled cuboid.
        if (marker is Waypoint && abs(marker.box.ysize - 1.0) < 1.0e-3) {
            emitFadeBox(marker.box, color)
        } else {
            Gizmos.cuboid(marker.box, GizmoStyle.strokeAndFill(stroke, STROKE_WIDTH, fill)).setAlwaysOnTop()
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
            val distance = eye.distanceTo(marker.center).roundToInt()
            val text = "$label  ${distance}m"
            val labelPos = marker.center.add(0.0, marker.box.ysize / 2.0 + 0.6, 0.0)
            Gizmos.billboardText(text, labelPos, TextGizmo.Style.forColorAndCentered(stroke)).setAlwaysOnTop()
        }
    }

    /**
     * Draws a one-block-tall spot as a fading pad: an outlined base square on the floor, the fill fading from
     * [FILL_ALPHA] at the base up to nothing at the top. The gizmo fill is a single flat color, so the fade is
     * faked by stacking thin fill-only slices whose alpha ramps down with height.
     */
    private fun emitFadeBox(box: AABB, color: Int) {
        val h = box.ysize
        for (i in 0 until FADE_SLICES) {
            val sliceMinY = box.minY + h * i / FADE_SLICES
            val sliceMaxY = box.minY + h * (i + 1) / FADE_SLICES
            val t = (i + 0.5f) / FADE_SLICES // 0 at the base, 1 at the top
            val sliceFill = ARGB.multiplyAlpha(color, FILL_ALPHA * (1.0f - t))
            val slice = AABB(box.minX, sliceMinY, box.minZ, box.maxX, sliceMaxY, box.maxZ)
            Gizmos.cuboid(slice, GizmoStyle.fill(sliceFill)).setAlwaysOnTop()
        }
        // Base outline: a flat square ring on the floor of the spot (a degenerate, zero-height cuboid).
        val base = AABB(box.minX, box.minY, box.minZ, box.maxX, box.minY, box.maxZ)
        Gizmos.cuboid(base, GizmoStyle.stroke(ARGB.opaque(color), STROKE_WIDTH)).setAlwaysOnTop()
    }

    /** Draws each standalone [PathRibbon] as its flowing chevron trail. */
    private fun emitPaths(paths: List<PathRibbon>, eye: Vec3) {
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
        val chevronColor = ARGB.multiplyAlpha(ARGB.opaque(color), config.arrowAlpha)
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
        private const val FILL_ALPHA = 0.20f
        private const val BEAM_ALPHA = 0.10f
        private const val BEAM_HEIGHT = 24.0
        private const val DB_LABEL_SCALE = 1.5f
        private const val FADE_SLICES = 12
        private const val ARROW_THICKNESS_REF_DIST = 5.0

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
