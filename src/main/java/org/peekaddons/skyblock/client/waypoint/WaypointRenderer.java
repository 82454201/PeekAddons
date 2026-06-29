package org.peekaddons.skyblock.client.waypoint;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.peekaddons.skyblock.client.config.ClassConfig;
import org.peekaddons.skyblock.client.config.PeekConfig;
import org.peekaddons.skyblock.client.data.F7DataLoader;
import org.peekaddons.skyblock.client.dungeon.DungeonClass;
import org.peekaddons.skyblock.client.dungeon.DungeonPhase;
import org.peekaddons.skyblock.client.dungeon.DungeonState;
import org.peekaddons.skyblock.client.gui.hud.GuideWidget;
import org.peekaddons.skyblock.client.gui.hud.WaypointIconOverlay;
import org.peekaddons.skyblock.client.gui.hud.WaypointIconOverlay.IconMarker;
import org.peekaddons.skyblock.client.gui.hud.WaypointIconOverlay.TextMarker;

/**
 * Draws the F7 boss-room waypoints in the world.
 *
 * <p>MC 26.x has no Fabric world-render event and renders the world fully retained-mode, so instead of
 * a {@code LevelRenderer} mixin we use the vanilla <b>gizmo</b> system (the same path debug shapes take):
 * gizmos emitted into {@link Minecraft#collectPerTickGizmos()} during a client tick are drawn by
 * {@code LevelRenderer} every frame until the next tick, with no debug flag gating them. So this engine
 * is just a tick listener — each tick it asks {@link F7Waypoints} for the active set and emits a box, an
 * optional beam, and a distance-labeled billboard for each, all {@code alwaysOnTop} so they show through
 * walls. Gizmos are drained per tick, so re-emitting every tick keeps them live without accumulating.
 *
 * <p>For the path-like phases (Maxor, Storm, Necron) it also draws a <b>tracer chain</b>: a line from
 * each waypoint to the next within that phase, so the route reads as an ordered path. The chain is
 * isolated per phase — it links a phase's spots start to finish but never bridges to the next phase. The
 * other phases (e.g. Goldor's terminals) get no chain. Tracer thickness and opacity come from the
 * {@code Settings} config ({@link PeekConfig#tracerThickness} / {@link PeekConfig#tracerAlpha}).
 */
public final class WaypointRenderer {

    /** Box outline thickness, in the gizmo system's stroke units. */
    private static final float STROKE_WIDTH = 2.0f;
    /** Fill opacity relative to the waypoint's color alpha. */
    private static final float FILL_ALPHA = 0.20f;
    /** Beam opacity relative to the waypoint's color alpha. */
    private static final float BEAM_ALPHA = 0.10f;
    /** How tall the beacon-style beam rises above the box, in blocks. */
    private static final double BEAM_HEIGHT = 24.0;

    // --- path rendering: an animated chevron ribbon (>>>>) flowing toward the destination ---
    // Chevron size, flow speed, opacity, thickness and spacing are all configurable in the dashboard
    // "Settings" category (PeekConfig.arrowSize / arrowSpeed / arrowAlpha / arrowThickness / arrowSpacing).

    /**
     * Dev-only preview toggle (see {@code /pa dev}): when on, waypoints are drawn at once ignoring
     * dungeon/floor state, so the routes can be eyeballed in singleplayer. {@link #devPreviewClass}
     * narrows it to one class; {@code null} means every class. Both static so the chat command can flip
     * them without a handle to the renderer.
     */
    private static boolean devPreview = false;
    private static DungeonClass devPreviewClass = null;

    /** Toggles the all-class dev preview, clearing any class filter. Returns the new on/off state. */
    public static boolean toggleDevPreview() {
        if (devPreview && devPreviewClass == null) {
            devPreview = false;
        } else {
            devPreview = true;
            devPreviewClass = null;
        }
        return devPreview;
    }

    /**
     * Shows the dev preview filtered to a single class, or toggles it off if that same class's preview
     * is already showing. Returns the new on/off state.
     */
    public static boolean toggleDevPreview(DungeonClass dungeonClass) {
        if (devPreview && devPreviewClass == dungeonClass) {
            devPreview = false;
            devPreviewClass = null;
            return false;
        }
        devPreview = true;
        devPreviewClass = dungeonClass;
        return true;
    }

    private final DungeonState dungeon;

    /** The phase a callout was last armed for; a change re-arms (clears {@link #firedCallouts}). */
    private DungeonPhase calloutPhase = null;
    /** Texts of callouts already shown this phase, so each fires once. */
    private final Set<String> firedCallouts = new HashSet<>();

    /** Labels of triggered waypoints the player is currently within range of, so each fires once per entry. */
    private final Set<String> insideTriggerLabels = new HashSet<>();

    /** Whether the local class's CORE trigger has fired this run (one-shot; hides the CORE setup after). */
    private boolean coreTriggered = false;

    /** Tracks which Goldor section doors are open, gating sectioned waypoints/labels/db-blocks. */
    private final GoldorSections goldorSections = new GoldorSections();

    /** The Storm-phase state machine (Tank); reset each time we (re)enter the Storm phase. */
    private final StormSequence storm = new StormSequence();
    private boolean stormRunning = false;

    public WaypointRenderer(DungeonState dungeon) {
        this.dungeon = dungeon;
    }

    /** Registers the per-tick emission hook. Call once from the client initializer. */
    public void register() {
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
    }

    private void onTick(Minecraft client) {
        // Reset the icon overlay each tick; the active branches below republish it when they have icons.
        // (Ticks run to completion before any frame renders, so clearing here then setting later is safe.)
        WaypointIconOverlay.clear();
        if (!PeekConfig.get().modEnabled || client.player == null || client.level == null) {
            return;
        }
        // Dev preview short-circuits the dungeon gating: draw every waypoint anywhere (singleplayer testing).
        if (devPreview) {
            emitPreview(client);
            return;
        }
        // Only the floor this mod targets, and only inside the boss fight.
        if (!dungeon.inSeventhFloorBoss()) {
            calloutPhase = null;   // left the fight — re-arm callouts on re-entry
            firedCallouts.clear();
            insideTriggerLabels.clear();  // re-arm proximity triggers on re-entry
            coreTriggered = false;        // re-arm the CORE trigger on re-entry
            goldorSections.reset();       // re-arm Goldor section doors on re-entry
            stormRunning = false;  // re-arm the Storm sequence on re-entry
            return;
        }

        DungeonClass localClass = dungeon.localClass();
        ClassConfig classConfig = PeekConfig.get().forClass(localClass);
        if (!classConfig.enabled) {
            return;
        }

        DungeonPhase phase = dungeon.phase();
        long millisInPhase = dungeon.millisInPhase();

        // CORE trigger: an invisible one-shot box. Once the player enters it, flip coreTriggered — which
        // both hides the CORE wall/label below and reveals the corestart→Core route (see F7Waypoints) — and
        // fire the guide once. The box itself is never drawn live (only white in /pa dev).
        AABB coreTrigger = F7DbBlocks.coreTrigger(phase, localClass);
        if (coreTrigger != null && !coreTriggered
                && coreTrigger.intersects(client.player.getBoundingBox())) {
            coreTriggered = true;
            GuideWidget.show(F7DataLoader.triggerMessage("goToCore", "Go to the core"));
        }

        // Section doors: latch any open this tick, so sectioned waypoints/labels/db-blocks reveal in step.
        goldorSections.poll(client.level, phase);

        // Guidance (the "Guide" HUD widget) fires from the phase/class/timing regardless of the per-boss
        // visibility toggle — that toggle only hides the in-world waypoints (boxes/beams/chevrons) below.
        fireCallouts(client, phase, localClass, millisInPhase);

        // Storm (Tank) is a guided state machine, not a static route — delegate to StormSequence. It also
        // pushes the Storm guide titles, so it runs here even if Storm's waypoints are toggled off.
        List<Waypoint> waypoints;
        if (phase == DungeonPhase.BOSS_STORM && localClass == DungeonClass.TANK) {
            if (!stormRunning) {
                storm.reset();
                stormRunning = true;
            }
            waypoints = storm.update(client, millisInPhase, ARGB.opaque(classConfig.color.argb()));
        } else {
            stormRunning = false;
            waypoints = F7Waypoints.forPhase(phase, localClass, classConfig, millisInPhase,
                    PeekConfig.get().party, coreTriggered, goldorSections);
        }

        // Per-boss visibility toggle (dashboard): hides this boss's in-world waypoints only.
        boolean localVisible = classConfig.phaseVisible(phase) && !waypoints.isEmpty();

        // Containment triggers run regardless of the visibility gate: the local class's own triggers fire
        // only while its route is shown, but global triggers fire for any class (even one with no route).
        fireTriggers(client, phase, localVisible ? waypoints : List.of());

        // Dungeon Breaker blocks (and their text labels) highlight independently of the per-class route /
        // visibility gate. Once the CORE trigger fires, the pre-trigger wall + label give way to the
        // reveal blocks, shown alongside the corestart→Core route.
        List<DbBlock> dbBlocks;
        List<F7DbBlocks.Label> dbLabels;
        if (coreTrigger != null && coreTriggered) {
            dbBlocks = F7DbBlocks.coreRevealBlocks(phase, localClass, goldorSections);
            dbLabels = List.of();
        } else {
            dbBlocks = F7DbBlocks.forPhase(phase, localClass, goldorSections);
            dbLabels = F7DbBlocks.labelsForPhase(phase, localClass, goldorSections);
        }

        if (!localVisible && dbBlocks.isEmpty() && dbLabels.isEmpty()) {
            return;
        }

        // Eye position so distances read from the head.
        Vec3 eye = client.player.getEyePosition();
        // Route our gizmos into the per-tick collector; drained and drawn by LevelRenderer each frame.
        try (var collecting = client.collectPerTickGizmos()) {
            if (localVisible) {
                emitGroup(waypoints, eye, phaseHasTracerChain(phase));
            }
            emitDbBlocks(dbBlocks);
        }
        // Sprites and text can't be drawn (well) as gizmos — hand them to the HUD overlay to project + draw.
        List<IconMarker> icons = new ArrayList<>();
        if (localVisible) {
            collectWaypointIcons(waypoints, icons);
        }
        collectDbBlockIcons(dbBlocks, icons);
        WaypointIconOverlay.publish(icons, dbLabelMarkers(dbLabels));
    }

    /** Draws each Dungeon Breaker block as a plain highlight box — no beam, label, path or tracer. */
    private static void emitDbBlocks(List<DbBlock> blocks) {
        for (DbBlock block : blocks) {
            int stroke = ARGB.opaque(block.color());
            int fill = ARGB.multiplyAlpha(block.color(), FILL_ALPHA);
            Gizmos.cuboid(block.box(), GizmoStyle.strokeAndFill(stroke, STROKE_WIDTH, fill)).setAlwaysOnTop();
        }
    }

    /** Base scale for db-block text labels — 50% bigger than normal (before the overlay's distance scaling). */
    private static final float DB_LABEL_SCALE = 1.5f;

    /** Text markers for each db-block label, in the configured db-block color, for the HUD overlay. */
    private static List<TextMarker> dbLabelMarkers(List<F7DbBlocks.Label> labels) {
        if (labels.isEmpty()) {
            return List.of();
        }
        int color = ARGB.opaque(PeekConfig.get().dbBlockColor.argb());
        List<TextMarker> markers = new ArrayList<>(labels.size());
        for (F7DbBlocks.Label label : labels) {
            markers.add(new TextMarker(Vec3.atCenterOf(label.pos()), label.text(), color, DB_LABEL_SCALE));
        }
        return markers;
    }

    /** Draws each CORE trigger box as a white wireframe — only for the {@code /pa dev} preview. */
    private static void emitTriggerBoxes(List<AABB> boxes) {
        int white = 0xFFFFFFFF;
        int fill = ARGB.multiplyAlpha(white, FILL_ALPHA);
        for (AABB box : boxes) {
            Gizmos.cuboid(box, GizmoStyle.strokeAndFill(white, STROKE_WIDTH, fill)).setAlwaysOnTop();
        }
    }

    /** Adds an opaque icon marker for each icon-bearing waypoint (at its center). */
    private static void collectWaypointIcons(List<Waypoint> waypoints, List<IconMarker> out) {
        for (Waypoint waypoint : waypoints) {
            Waypoint.Icon icon = waypoint.icon();
            if (icon != null) {
                out.add(new IconMarker(waypoint.center(), icon.texture(), icon.size(), 0xFFFFFFFF));
            }
        }
    }

    /** Adds a translucent Haste icon marker for each Dungeon Breaker block (at its center). */
    private static void collectDbBlockIcons(List<DbBlock> blocks, List<IconMarker> out) {
        for (DbBlock block : blocks) {
            out.add(new IconMarker(block.box().getCenter(), F7DbBlocks.HASTE_ICON.texture(),
                    F7DbBlocks.HASTE_ICON.size(), F7DbBlocks.HASTE_ICON_ARGB));
        }
    }

    /**
     * Fires each triggered waypoint's message once when the player enters its box, re-arming when the
     * player leaves the box (or the waypoint goes away). Evaluates the local class's shown waypoints
     * ({@code localWaypoints}) plus every class's {@link Waypoint.Trigger#global() global} triggers, so a
     * global trigger fires whatever class the local player is.
     */
    private void fireTriggers(Minecraft client, DungeonPhase phase, List<Waypoint> localWaypoints) {
        List<Waypoint> triggerable = new ArrayList<>(localWaypoints);
        triggerable.addAll(F7Waypoints.globalTriggerWaypoints(phase));
        evaluateTriggers(client, triggerable);
    }

    /**
     * Shows each triggered waypoint's message once when the player enters its box, re-arming when the
     * player leaves the box (or the waypoint goes away). Waypoints without a trigger are ignored.
     */
    private void evaluateTriggers(Minecraft client, List<Waypoint> triggerable) {
        AABB playerBox = client.player.getBoundingBox();
        Set<String> stillInside = new HashSet<>();
        for (Waypoint waypoint : triggerable) {
            if (waypoint.trigger() == null || !waypoint.box().intersects(playerBox)) {
                continue;
            }
            // add() dedupes labels shared by a local and a global entry, so each message fires once.
            if (stillInside.add(waypoint.label()) && !insideTriggerLabels.contains(waypoint.label())) {
                GuideWidget.show(waypoint.trigger().message());   // newly entered the box
            }
        }
        insideTriggerLabels.clear();
        insideTriggerLabels.addAll(stillInside);
    }

    /** Whether the given phase's waypoints form an ordered path that should be linked by a tracer chain. */
    private static boolean phaseHasTracerChain(DungeonPhase phase) {
        return phase == DungeonPhase.BOSS_MAXOR
                || phase == DungeonPhase.BOSS_STORM
                || phase == DungeonPhase.BOSS_NECRON;
    }

    /**
     * Dev preview: draw the static route waypoints (plus Storm spots for Tank), ignoring dungeon state
     * but still honoring each class's per-boss visibility toggles. Each (class, phase) group is emitted
     * on its own so the tracer chain links only same-phase spots, never across phases or classes.
     */
    private void emitPreview(Minecraft client) {
        PeekConfig config = PeekConfig.get();
        DungeonClass filter = devPreviewClass;
        Vec3 eye = client.player.getEyePosition();
        List<IconMarker> icons = new ArrayList<>();
        List<Waypoint> triggerable = new ArrayList<>();
        // Show every class's Dungeon Breaker blocks (and labels), across all phases, in the preview.
        List<DbBlock> dbBlocks = F7DbBlocks.allForPreview();
        List<F7DbBlocks.Label> dbLabels = F7DbBlocks.allLabelsForPreview();
        try (var collecting = client.collectPerTickGizmos()) {
            for (F7Waypoints.PreviewGroup group : F7Waypoints.allForPreview(config, filter)) {
                emitGroup(group.waypoints(), eye, phaseHasTracerChain(group.phase()));
                collectWaypointIcons(group.waypoints(), icons);
                triggerable.addAll(group.waypoints());
            }
            // Storm is Tank-only; include it only when previewing all classes or Tank, and only if the
            // Tank's Storm toggle is on (matches the live per-boss visibility behavior).
            if (filter == null || filter == DungeonClass.TANK) {
                ClassConfig tank = config.forClass(DungeonClass.TANK);
                if (tank.phaseVisible(DungeonPhase.BOSS_STORM)) {
                    emitGroup(StormSequence.previewWaypoints(ARGB.opaque(tank.color.argb())), eye, true);
                }
            }
            emitDbBlocks(dbBlocks);
            // CORE trigger boxes are invisible in normal play but shown white here so they can be checked.
            emitTriggerBoxes(F7DbBlocks.allCoreTriggersForPreview());
        }
        collectDbBlockIcons(dbBlocks, icons);
        WaypointIconOverlay.publish(icons, dbLabelMarkers(dbLabels));
        // Let triggers fire in the preview too, so /pa dev can be used to test them in singleplayer.
        evaluateTriggers(client, triggerable);
    }

    /** Shows each phase callout once, on the "Guide" HUD widget, when its time arrives. */
    private void fireCallouts(Minecraft client, DungeonPhase phase, DungeonClass localClass, long millisInPhase) {
        if (phase != calloutPhase) {
            calloutPhase = phase;
            firedCallouts.clear();
        }
        int elapsedSec = (int) (millisInPhase / 1000L);
        for (F7Waypoints.Callout callout : F7Waypoints.calloutsFor(phase, localClass)) {
            if (elapsedSec >= callout.atSec() && firedCallouts.add(callout.message())) {
                // The callout's message key resolves to its text in guide.json (timedMessages).
                GuideWidget.show(F7DataLoader.timedMessage(callout.message(), callout.message()));
            }
        }
    }

    /** Draws every waypoint's marker, then (when {@code chain}) the tracer linking this phase's spots. */
    private static void emitGroup(List<Waypoint> waypoints, Vec3 eye, boolean chain) {
        for (Waypoint waypoint : waypoints) {
            emitMarker(waypoint, eye);
        }
        if (chain) {
            emitChain(waypoints);
        }
    }

    /** A tracer chain: a line from each waypoint to the next, using the configured thickness + opacity. */
    private static void emitChain(List<Waypoint> waypoints) {
        if (waypoints.size() < 2) {
            return;
        }
        PeekConfig config = PeekConfig.get();
        float width = config.tracerThickness;
        float alpha = config.tracerAlpha;
        for (int i = 0; i < waypoints.size() - 1; i++) {
            Waypoint from = waypoints.get(i);
            Waypoint to = waypoints.get(i + 1);
            int color = ARGB.multiplyAlpha(ARGB.opaque(from.color()), alpha);
            Gizmos.line(from.center(), to.center(), color, width).setAlwaysOnTop();
        }
    }

    private static void emitMarker(Waypoint waypoint, Vec3 eye) {
        int color = waypoint.color();
        int stroke = ARGB.opaque(color);
        int fill = ARGB.multiplyAlpha(color, FILL_ALPHA);

        Gizmos.cuboid(waypoint.box(), GizmoStyle.strokeAndFill(stroke, STROKE_WIDTH, fill)).setAlwaysOnTop();

        if (waypoint.beam()) {
            AABB box = waypoint.box();
            AABB beam = new AABB(
                    box.minX + 0.35, box.minY, box.minZ + 0.35,
                    box.maxX - 0.35, box.minY + BEAM_HEIGHT, box.maxZ - 0.35);
            Gizmos.cuboid(beam, GizmoStyle.fill(ARGB.multiplyAlpha(color, BEAM_ALPHA))).setAlwaysOnTop();
        }

        int distance = (int) Math.round(eye.distanceTo(waypoint.center()));
        String text = waypoint.label() + "  " + distance + "m";
        Vec3 labelPos = waypoint.center().add(0.0, waypoint.box().getYsize() / 2.0 + 0.6, 0.0);
        Gizmos.billboardText(text, labelPos, TextGizmo.Style.forColorAndCentered(stroke)).setAlwaysOnTop();

        if (waypoint.path().size() >= 2) {
            emitPath(waypoint.path(), color);
        }
    }

    /**
     * Draws the waypoint's path as a dense ribbon of chevrons (">>>>") pointing along the route toward
     * the destination, scrolling forward over time so it reads as a flowing arrow trail. Chevrons are
     * placed at fixed arc-length intervals across the whole polyline (seamless around corners), and the
     * points are used exactly as given (a path typically ends on the waypoint's own block). Re-emitted
     * each tick, so the animation phase comes from wall-clock time.
     */
    private static void emitPath(List<Vec3> path, int color) {
        double total = 0.0;
        for (int i = 0; i < path.size() - 1; i++) {
            total += path.get(i + 1).distanceTo(path.get(i));
        }
        if (total < 1.0e-3) {
            return;
        }
        PeekConfig config = PeekConfig.get();
        double size = config.arrowSize;
        double spacing = size * config.arrowSpacing;
        if (spacing < 1.0e-2) {
            return;
        }
        int chevronColor = ARGB.multiplyAlpha(ARGB.opaque(color), config.arrowAlpha);
        float thickness = config.arrowThickness;

        // Walk the polyline placing a chevron every `spacing` of arc length, scrolled forward at the
        // configured blocks/second so the ribbon flows seamlessly toward the destination. Cast the time
        // to double first — `long * float` would quantize to ~90s steps and freeze the animation.
        double scroll = ((double) System.currentTimeMillis() * config.arrowSpeed / 1000.0) % spacing;
        double nextDist = scroll;
        double segStart = 0.0;
        for (int i = 0; i < path.size() - 1; i++) {
            Vec3 a = path.get(i);
            Vec3 b = path.get(i + 1);
            double segLen = b.distanceTo(a);
            if (segLen < 1.0e-3) {
                continue;
            }
            Vec3 dir = b.subtract(a).scale(1.0 / segLen);
            Vec3 perp = dir.cross(new Vec3(0.0, 1.0, 0.0));
            perp = perp.lengthSqr() < 1.0e-6 ? new Vec3(1.0, 0.0, 0.0) : perp.normalize();
            while (nextDist < segStart + segLen) {
                Vec3 pos = a.add(dir.scale(nextDist - segStart));
                emitChevron(pos, dir, perp, chevronColor, size, thickness);
                nextDist += spacing;
            }
            segStart += segLen;
        }
    }

    /** A single ">"-shaped chevron at {@code pos}, pointing along {@code dir} ({@code perp} horizontal). */
    private static void emitChevron(Vec3 pos, Vec3 dir, Vec3 perp, int color, double size, float thickness) {
        Vec3 tip = pos.add(dir.scale(size));
        Vec3 back = pos.subtract(dir.scale(size));
        Vec3 left = back.add(perp.scale(size));
        Vec3 right = back.subtract(perp.scale(size));
        Gizmos.line(left, tip, color, thickness).setAlwaysOnTop();
        Gizmos.line(right, tip, color, thickness).setAlwaysOnTop();
    }
}
